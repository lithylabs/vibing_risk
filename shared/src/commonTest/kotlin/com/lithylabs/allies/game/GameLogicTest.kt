package com.lithylabs.allies.game

import kotlin.random.*
import kotlin.test.*

class GameLogicTest {

    @Test
    fun `initializeBoard assigns every country and reaches troop target per player`() {
        val mapConfig = MapConfig(
            width = 100.0,
            height = 100.0,
            countries = List(12) { index ->
                MapCountryConfig(
                    id = "country_$index",
                    name = "Country $index",
                    path = "",
                )
            },
        )

        val playerIds = listOf(0, 1, 2)
        val gameState = GameLogic.initializeBoard(
            mapConfig = mapConfig,
            playerIds = playerIds,
            initialTroopsPerPlayer = 16,
            random = Random(1234),
        )

        assertEquals(playerIds.toSet(), gameState.players.keys)
        assertEquals(playerIds.size, gameState.players.values.map { it.colorArgb }.distinct().size)
        assertEquals(playerIds, gameState.playerOrder)
        assertEquals(mapConfig.countries.size, gameState.initialMap.size)
        assertTrue(gameState.initialMap.keys.containsAll(mapConfig.countries.map { it.id }))
        assertEquals(mapConfig.countries.size + 2, gameState.cardDeck.size)
        assertTrue(gameState.cardDeck.mapNotNull { it.countryId }.containsAll(mapConfig.countries.map { it.id }))
        playerIds.forEach { playerId ->
            val countries = gameState.initialMap.values.filter { it.ownerId == playerId }
            assertTrue(countries.isNotEmpty())
            assertEquals(16, countries.sumOf { it.troopCount })
            assertTrue(gameState.cardHands.getValue(playerId).isEmpty())
        }

        val firstTurn = gameState.turns.single()
        assertEquals(0, firstTurn.turnIndex)
        assertEquals(1, firstTurn.roundNumber)
        assertEquals(playerIds.first(), firstTurn.playerId)
        assertEquals(gameState.initialMap, firstTurn.startingMap)
        assertEquals(GameAction.InitializeGame(0, playerIds = playerIds, initialMap = gameState.initialMap), firstTurn.actions[0])
        assertEquals(GameAction.StartTurn(1, playerId = playerIds.first(), roundNumber = 1, resources = firstTurn.resourceGain), firstTurn.actions[1])
    }

    @Test
    fun `initial troops per player follows classic Risk player count table`() {
        assertEquals(40, GameLogic.initialTroopsPerPlayer(2))
        assertEquals(35, GameLogic.initialTroopsPerPlayer(3))
        assertEquals(30, GameLogic.initialTroopsPerPlayer(4))
        assertEquals(25, GameLogic.initialTroopsPerPlayer(5))
        assertEquals(20, GameLogic.initialTroopsPerPlayer(6))
    }

    @Test
    fun `initializeBoard fails when player owns more countries than troop target`() {
        val mapConfig = MapConfig(
            width = 100.0,
            height = 100.0,
            countries = List(5) { index ->
                MapCountryConfig(
                    id = "country_$index",
                    name = "Country $index",
                    path = "",
                )
            },
        )

        val error = runCatching {
            GameLogic.initializeBoard(
                mapConfig = mapConfig,
                playerIds = listOf(0, 1),
                initialTroopsPerPlayer = 2,
                random = Random(1),
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `initializeBoard requires at least two players`() {
        val error = runCatching {
            GameLogic.initializeBoard(
                mapConfig = testMapConfig(),
                playerIds = listOf(0),
                random = Random(1),
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `initializeBoard supports no more than six players`() {
        val error = runCatching {
            GameLogic.initializeBoard(
                mapConfig = testMapConfig(),
                playerIds = (0..6).toList(),
                random = Random(1),
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `initializeBoard applies provided player controllers`() {
        val gameState = GameLogic.initializeBoard(
            mapConfig = testMapConfig(),
            playerIds = listOf(0, 1),
            playerControllers = mapOf(1 to PlayerController.RandomAi),
            random = Random(1),
        )

        assertEquals(PlayerController.Human, gameState.players.getValue(0).controller)
        assertEquals(PlayerController.RandomAi, gameState.players.getValue(1).controller)
    }

    @Test
    fun `adjust draft troops records action and projected state spends draft resources`() {
        val gameState = testGameState()

        val updatedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AdjustDraftTroops(
                actionIndex = 0,
                country = "a",
                numberTroops = 1,
            ),
        )
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertEquals(4, currentState.map.getValue("a").troopCount)
        assertEquals(2, currentState.resources)
        assertEquals(1, updatedState.turns.single().actions.size)
        assertEquals(gameState.initialMap, updatedState.turns.single().startingMap)
    }

    @Test
    fun `turn advances draft attack fortify and next player`() {
        val draftedState = testGameState(startingResources = 0)

        val attackState = GameLogic.endDraft(draftedState)
        val fortifyState = GameLogic.endAttack(attackState)
        val nextPlayerState = GameLogic.endTurn(fortifyState)

        assertEquals(TurnPhase.Attack, GameLogic.projectCurrentState(attackState).phase)
        assertEquals(TurnPhase.Fortify, GameLogic.projectCurrentState(fortifyState).phase)
        assertTrue(nextPlayerState.turns.first().completed)

        val currentState = GameLogic.projectCurrentState(nextPlayerState)
        assertEquals(1, currentState.playerId)
        assertEquals(1, currentState.turnIndex)
        assertEquals(1, currentState.roundNumber)
        assertEquals(TurnPhase.Draft, currentState.phase)
        assertEquals(3, currentState.resources)
        assertEquals(GameAction.StartTurn(0, playerId = 1, roundNumber = 1, resources = 3), nextPlayerState.turns.last().actions.single())
    }

    @Test
    fun `random ai drafts and advances to next player`() {
        val gameState = testGameState(startingResources = 1).copy(
            players = mapOf(
                0 to PlayerState(id = 0, colorArgb = 0xFFE53935.toInt(), controller = PlayerController.RandomAi),
                1 to PlayerState(id = 1, colorArgb = 0xFF1E88E5.toInt()),
            ),
        )
        val mapConfig = testMapConfig().copy(
            countries = testMapConfig().countries.map { it.copy(connectedCountries = emptyList()) },
        )

        val updatedState = RandomAi.playTurn(
            gameState = gameState,
            mapConfig = mapConfig,
            random = Random(1),
        )
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertTrue(updatedState.turns.first().completed)
        assertEquals(1, currentState.playerId)
        assertEquals(TurnPhase.Draft, currentState.phase)
        assertEquals(4, updatedState.turns.first().actions.size)
        assertTrue(updatedState.turns.first().actions.any { it is GameAction.AdjustDraftTroops })
    }

    @Test
    fun `resource gain includes controlled continent bonuses when starting next turn`() {
        val mapConfig = testMapConfig().copy(
            continents = listOf(
                ContinentConfig(
                    id = "home",
                    name = "Home",
                    countryIds = listOf("b"),
                    troopBonus = 2,
                )
            )
        )
        val draftedState = testGameState(startingResources = 0)

        val attackState = GameLogic.endDraft(draftedState)
        val fortifyState = GameLogic.endAttack(attackState)
        val nextPlayerState = GameLogic.endTurn(fortifyState, mapConfig = mapConfig)
        val currentState = GameLogic.projectCurrentState(nextPlayerState)

        assertEquals(5, currentState.resources)
        assertEquals(5, currentState.resourceGain)
    }

    @Test
    fun `partial continent ownership does not add resource bonus`() {
        val mapConfig = testMapConfig().copy(
            continents = listOf(
                ContinentConfig(
                    id = "split",
                    name = "Split",
                    countryIds = listOf("a", "b"),
                    troopBonus = 2,
                )
            )
        )

        assertEquals(3, GameLogic.calculateResourceGain(mapConfig, testCountries(), playerId = 0))
    }

    @Test
    fun `attack stores resolved result and projection captures target`() {
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        )

        val updatedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = Random(1),
        )
        val attackAction = updatedState.turns.single().actions.last() as GameAction.AttackCountry
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertTrue(attackAction.conquered)
        assertEquals(3, attackAction.attackerTroops)
        assertEquals(1, attackAction.defenderTroops)
        assertEquals(2, attackAction.availableAttackers)
        assertEquals(2, attackAction.combatTroops)
        assertEquals(1.0, attackAction.winProbability)
        assertEquals(1, attackAction.defenderLosses)
        assertEquals(2, attackAction.attackerLosses + attackAction.movedTroops)
        assertEquals(0, currentState.map.getValue("b").ownerId)
        assertTrue(currentState.map.getValue("b").troopCount in 1..2)
        assertEquals(1, currentState.map.getValue("a").troopCount)
    }

    @Test
    fun `attack caps combat troops at two times defender troops`() {
        val countries = linkedMapOf(
            "a" to CountryState(ownerId = 0, troopCount = 201),
            "b" to CountryState(ownerId = 1, troopCount = 10),
            "c" to CountryState(ownerId = 0, troopCount = 1),
        )
        val gameState = testGameState(
            countries = countries,
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        )

        val updatedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = Random(1),
        )
        val attackAction = updatedState.turns.single().actions.last() as GameAction.AttackCountry
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertTrue(attackAction.conquered)
        assertEquals(200, attackAction.availableAttackers)
        assertEquals(20, attackAction.combatTroops)
        assertEquals(1.0, attackAction.winProbability)
        assertEquals(10, attackAction.defenderLosses)
        assertEquals(200, attackAction.attackerLosses + attackAction.movedTroops)
        assertEquals(1, currentState.map.getValue("a").troopCount)
        assertEquals(attackAction.movedTroops, currentState.map.getValue("b").troopCount)
    }

    @Test
    fun `conquered moved troops are appended after attack resolution`() {
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        )
        val attackedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = Random(1),
        )

        val attackAction = attackedState.turns.single().actions.last() as GameAction.AttackCountry
        val updatedState = GameLogic.applyAction(
            gameState = attackedState,
            mapConfig = testMapConfig(),
            action = GameAction.MoveConqueredTroops(
                actionIndex = 2,
                attackActionIndex = 1,
                remainingTroops = attackAction.attackerTroops - attackAction.attackerLosses - 1,
                movedTroops = 1,
            ),
        )
        val moveAction = updatedState.turns.single().actions.last() as GameAction.MoveConqueredTroops
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertEquals(1, moveAction.movedTroops)
        assertEquals(1, currentState.map.getValue("b").troopCount)
        assertEquals(
            attackAction.attackerTroops - attackAction.attackerLosses - 1,
            currentState.map.getValue("a").troopCount,
        )
    }

    @Test
    fun `incorporateUpdate replaces matching turn with server version`() {
        val gameState = testGameState()
        val serverTurn = gameState.turns.single().copy(
            actions = listOf(
                GameAction.AdjustDraftTroops(
                    actionIndex = 0,
                    country = "a",
                    numberTroops = 1,
                )
            )
        )

        val updatedState = GameLogic.incorporateUpdate(
            gameState = gameState,
            update = GameStateUpdate(turns = listOf(serverTurn)),
        )

        assertEquals(serverTurn, updatedState.turns.single())
        assertEquals(4, GameLogic.projectCurrentState(updatedState).map.getValue("a").troopCount)
    }

    @Test
    fun `conquering during attack awards one card at end of turn`() {
        val card = RiskCard(id = "country:a", symbol = RiskCardSymbol.Infantry, countryId = "a")
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        ).copy(
            cardDeck = listOf(card),
            cardHands = mapOf(0 to emptyList(), 1 to emptyList()),
        )
        val attackedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = Random(1),
        )
        val fortifyState = GameLogic.endAttack(attackedState)

        val nextPlayerState = GameLogic.endTurn(fortifyState, random = Random(1))

        assertEquals(listOf(card), nextPlayerState.cardHands.getValue(0))
        assertTrue(nextPlayerState.cardDeck.isEmpty())
        assertEquals(GameAction.AwardCard(4, playerId = 0, cardId = card.id), nextPlayerState.turns.first().actions.last())
    }

    @Test
    fun `eliminating player transfers defender cards to attacker`() {
        val attackerCard = RiskCard(id = "attacker", symbol = RiskCardSymbol.Infantry, countryId = "a")
        val defenderCards = listOf(
            RiskCard(id = "defender:0", symbol = RiskCardSymbol.Cavalry, countryId = "b"),
            RiskCard(id = "defender:1", symbol = RiskCardSymbol.Artillery, countryId = "c"),
        )
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        ).copy(
            cardHands = mapOf(0 to listOf(attackerCard), 1 to defenderCards),
        )

        val updatedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = Random(1),
        )

        assertEquals(listOf(attackerCard) + defenderCards, updatedState.cardHands.getValue(0))
        assertTrue(updatedState.cardHands.getValue(1).isEmpty())
        assertEquals(
            GameAction.PlayerEliminated(
                actionIndex = 2,
                playerId = 1,
                eliminatedByPlayerId = 0,
                transferredCardIds = defenderCards.map { it.id },
            ),
            updatedState.turns.single().actions.last(),
        )
    }

    @Test
    fun `eliminating player with more than five cards returns attacker to draft`() {
        val attackerCards = List(4) { index ->
            RiskCard(id = "attacker:$index", symbol = RiskCardSymbol.Infantry, countryId = "a")
        }
        val defenderCards = List(2) { index ->
            RiskCard(id = "defender:$index", symbol = RiskCardSymbol.Cavalry, countryId = "b")
        }
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        ).copy(
            cardHands = mapOf(0 to attackerCards, 1 to defenderCards),
        )

        val updatedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = Random(1),
        )
        val resumeDraftAction = updatedState.turns.single().actions.last()
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertTrue(resumeDraftAction is GameAction.ResumeDraft)
        assertEquals(TurnPhase.Draft, currentState.phase)
        assertEquals(attackerCards + defenderCards, updatedState.cardHands.getValue(0))
        assertTrue(updatedState.cardHands.getValue(1).isEmpty())
    }

    @Test
    fun `trade cards adds draft resources discards cards and advances bonus`() {
        val cards = listOf(
            RiskCard(id = "infantry", symbol = RiskCardSymbol.Infantry, countryId = "a"),
            RiskCard(id = "cavalry", symbol = RiskCardSymbol.Cavalry, countryId = "b"),
            RiskCard(id = "artillery", symbol = RiskCardSymbol.Artillery, countryId = "c"),
        )
        val gameState = testGameState().copy(
            cardHands = mapOf(0 to cards, 1 to emptyList()),
        )

        val updatedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.TradeCards(
                actionIndex = 0,
                cardIds = cards.map { it.id },
            ),
        )
        val tradeAction = updatedState.turns.single().actions.single() as GameAction.TradeCards
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertEquals(4, tradeAction.troopBonus)
        assertEquals(7, currentState.resources)
        assertTrue(updatedState.cardHands.getValue(0).isEmpty())
        assertEquals(cards, updatedState.cardDiscards)
        assertEquals(6, updatedState.nextCardTradeBonus)
    }

    @Test
    fun `draft cannot end while current player has five cards`() {
        val cards = List(5) { index ->
            RiskCard(id = "card:$index", symbol = RiskCardSymbol.Infantry, countryId = "country_$index")
        }
        val gameState = testGameState(startingResources = 0).copy(
            cardHands = mapOf(0 to cards, 1 to emptyList()),
        )

        val error = runCatching {
            GameLogic.endDraft(gameState)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `fortify allows countries connected through ownership`() {
        val gameState = testGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = 0, troopCount = 3),
                "b" to CountryState(ownerId = 0, troopCount = 1),
                "c" to CountryState(ownerId = 0, troopCount = 1),
            ),
            actions = listOf(
                GameAction.EndDraft(actionIndex = 0),
                GameAction.EndAttack(actionIndex = 1),
            ),
            startingResources = 0,
        )

        val updatedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.FortifyCountry(
                actionIndex = 2,
                sourceCountry = "a",
                targetCountry = "c",
            ),
        )
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertEquals(2, currentState.map.getValue("a").troopCount)
        assertEquals(2, currentState.map.getValue("c").troopCount)
    }
}

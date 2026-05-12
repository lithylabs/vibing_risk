package com.lithylabs.allies.game

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.ai.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*
import kotlin.test.*

class GameLogicTest {

    @Test
    fun `createInitialStep assigns every country and reaches troop target per player`() {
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

        val playerIds = listOf("0", "1", "2")
        val players = GamePlayerFactory.createPlayers(
            humanIds = playerIds,
            random = Random(1234),
        )
        val initialStep = GameLogic.createInitialStep(
            mapConfig = mapConfig,
            players = players,
            initialTroopsPerPlayer = 16,
            random = Random(1234),
        )
        val gameState = initialStep.gameState

        assertEquals(playerIds, gameState.players.map(PlayerState::id))
        assertEquals(playerIds.size, gameState.players.map { it.colorPaletteIndex }.distinct().size)
        assertEquals(mapConfig.countries.size, gameState.map.size)
        assertTrue(gameState.map.keys.containsAll(mapConfig.countries.map { it.id }))
        assertEquals(mapConfig.countries.size + 2, gameState.cardDeck.size)
        assertTrue(gameState.cardDeck.mapNotNull { it.countryId }.containsAll(mapConfig.countries.map { it.id }))
        playerIds.forEach { playerId ->
            val countries = gameState.map.values.filter { it.ownerId == playerId }
            assertTrue(countries.isNotEmpty())
            assertEquals(16, countries.sumOf { it.troopCount })
            assertTrue(gameState.player(playerId).cards.isEmpty())
        }

        assertEquals(0, gameState.turnIndex)
        assertEquals(1, gameState.roundNumber)
        assertEquals(playerIds.first(), gameState.currentPlayerId)
        assertEquals(
            GameAction.StartGame(0, playerId = playerIds.first()),
            initialStep.action,
        )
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
    fun `createInitialStep fails when player owns more countries than troop target`() {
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
            GameLogic.createInitialStep(
                mapConfig = mapConfig,
                players = testPlayers(0, 1),
                initialTroopsPerPlayer = 2,
                random = Random(1),
            )
        }.exceptionOrNull()

        assertErrorCode(ErrorCode.GAME_INVALID_INITIAL_TROOPS, error)
    }

    @Test
    fun `createInitialStep requires at least two players`() {
        val error = runCatching {
            GameLogic.createInitialStep(
                mapConfig = testMapConfig(),
                players = testPlayers(0),
                random = Random(1),
            )
        }.exceptionOrNull()

        assertErrorCode(ErrorCode.GAME_INVALID_PLAYER_COUNT, error)
    }

    @Test
    fun `createInitialStep supports no more than six players`() {
        val error = runCatching {
            GameLogic.createInitialStep(
                mapConfig = testMapConfig(),
                players = testPlayers(0, 1, 2, 3, 4, 5, 6),
                random = Random(1),
            )
        }.exceptionOrNull()

        assertErrorCode(ErrorCode.GAME_INVALID_PLAYER_COUNT, error)
    }

    @Test
    fun `createInitialStep applies provided player controllers`() {
        val players = GamePlayerFactory.createPlayers(
            humanIds = listOf("0"),
            aiControllers = listOf(PlayerController.RandomAi),
            random = Random(1),
        )
        val gameState = GameLogic.createInitialStep(
            mapConfig = testMapConfig(),
            players = players,
            random = Random(1),
        ).gameState

        assertEquals(PlayerController.Human, gameState.player("0").controller)
        assertEquals(PlayerController.RandomAi, gameState.player("Ai0").controller)
        assertEquals("Player 0", gameState.player("0").name)
        assertTrue(gameState.player("Ai0").name.startsWith("General "))
    }

    @Test
    fun `adjust draft troops records action and projected state spends draft resources`() {
        val gameState = testGameState()

        val applied = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AdjustDraftTroops(
                actionIndex = 0,
                country = "a",
                numberTroops = 1,
            ),
        )
        val updatedState = applied.gameState
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertEquals(4, currentState.map.getValue("a").troopCount)
        assertEquals(2, currentState.playerResources)
        assertEquals(1, applied.actions.size)
    }

    @Test
    fun `negative draft adjustment refunds resources up to drafted troops this phase`() {
        val gameState = testGameState()

        val drafted = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AdjustDraftTroops(
                actionIndex = 0,
                country = "a",
                numberTroops = 2,
            ),
        )
        val refunded = GameLogic.applyAction(
            gameState = drafted.gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AdjustDraftTroops(
                actionIndex = 1,
                country = "a",
                numberTroops = -1,
            ),
            actionHistory = drafted.actions,
        )
        val currentState = GameLogic.projectCurrentState(refunded.gameState)

        assertEquals(4, currentState.map.getValue("a").troopCount)
        assertEquals(2, currentState.playerResources)
    }

    @Test
    fun `negative draft adjustment cannot remove preexisting troops`() {
        val gameState = testGameState()

        assertFailsWithErrorCode(ErrorCode.GAME_INVALID_DRAFT_TROOPS) {
            GameLogic.applyAction(
                gameState = gameState,
                mapConfig = testMapConfig(),
                action = GameAction.AdjustDraftTroops(
                    actionIndex = 0,
                    country = "a",
                    numberTroops = -1,
                ),
            )
        }
    }

    @Test
    fun `turn advances draft attack fortify and next player`() {
        val draftedState = testGameState(startingResources = 0)

        val attackState = endDraft(draftedState)
        val fortifyState = endAttack(attackState)
        val nextPlayerState = GameLogic.endTurn(fortifyState)

        assertEquals(TurnPhase.Attack, GameLogic.projectCurrentState(attackState).phase)
        assertEquals(TurnPhase.Fortify, GameLogic.projectCurrentState(fortifyState).phase)
        val currentState = GameLogic.projectCurrentState(nextPlayerState)
        assertEquals("1", currentState.currentPlayerId)
        assertEquals(1, currentState.turnIndex)
        assertEquals(1, currentState.roundNumber)
        assertEquals(TurnPhase.Draft, currentState.phase)
        assertEquals(3, currentState.playerResources)
        assertEquals(1, nextPlayerState.turnIndex)
    }

    @Test
    fun `random ai drafts and advances to next player`() {
        val gameState = testGameState(startingResources = 1).copy(
            players = listOf(
                PlayerState(
                    id = "0",
                    colorPaletteIndex = 0,
                    controller = PlayerController.RandomAi,
                ),
                PlayerState(
                    id = "1",
                    colorPaletteIndex = 1,
                ),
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

        assertEquals("1", currentState.currentPlayerId)
        assertEquals(TurnPhase.Draft, currentState.phase)
    }

    @Test
    fun `continent ai uses random ai behavior for now`() {
        val gameState = testGameState(startingResources = 1).copy(
            players = listOf(
                PlayerState(
                    id = "0",
                    colorPaletteIndex = 0,
                    controller = PlayerController.ContinentAi,
                ),
                PlayerState(
                    id = "1",
                    colorPaletteIndex = 1,
                ),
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

        assertEquals("1", currentState.currentPlayerId)
        assertEquals(TurnPhase.Draft, currentState.phase)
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

        val attackState = endDraft(draftedState)
        val fortifyState = endAttack(attackState)
        val nextPlayerState = GameLogic.endTurn(fortifyState, mapConfig = mapConfig)
        val currentState = GameLogic.projectCurrentState(nextPlayerState)

        assertEquals(5, currentState.playerResources)
        assertEquals(5, currentState.playerResourceGain)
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

        assertEquals(3, GameLogic.calculateResourceGain(mapConfig, testCountries(), playerId = "0"))
    }

    @Test
    fun `attack stores resolved result and projection captures target`() {
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        )

        val applied = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = GameLogicDiceSequenceRandom(6, 6, 5),
        )
        val updatedState = applied.gameState
        val attackAction = applied.actions.last() as GameAction.AttackCountry
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertTrue(attackAction.conquered)
        assertEquals(3, attackAction.attackerTroops)
        assertEquals(1, attackAction.defenderTroops)
        assertEquals(2, attackAction.availableAttackers)
        assertEquals(2, attackAction.combatTroops)
        assertEquals(
            CombatHandler.getOdds(attackerTotal = 2, defenderTotal = 1).percentWin / 100.0,
            attackAction.winProbability,
            absoluteTolerance = 0.0000001,
        )
        assertEquals(1, attackAction.defenderLosses)
        assertEquals(2, attackAction.attackerLosses + attackAction.movedTroops)
        assertEquals("0", currentState.map.getValue("b").ownerId)
        assertTrue(currentState.map.getValue("b").troopCount in 1..2)
        assertEquals(1, currentState.map.getValue("a").troopCount)
    }

    @Test
    fun `attack uses all available troops as combat troops`() {
        val countries = linkedMapOf(
            "a" to CountryState(ownerId = "0", troopCount = 201),
            "b" to CountryState(ownerId = "1", troopCount = 10),
            "c" to CountryState(ownerId = "0", troopCount = 1),
        )
        val gameState = testGameState(
            countries = countries,
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        )

        val applied = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = Random(1),
        )
        val updatedState = applied.gameState
        val attackAction = applied.actions.last() as GameAction.AttackCountry
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertTrue(attackAction.conquered)
        assertEquals(200, attackAction.availableAttackers)
        assertEquals(200, attackAction.combatTroops)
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
        val attacked = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = GameLogicDiceSequenceRandom(6, 6, 5),
        )
        val attackedState = attacked.gameState

        val attackAction = attacked.actions.last() as GameAction.AttackCountry
        val moved = GameLogic.applyAction(
            gameState = attackedState,
            mapConfig = testMapConfig(),
            action = GameAction.AdjustAttackMove(
                actionIndex = 2,
                attackerCountry = attackAction.attackerCountry,
                defenderCountry = attackAction.defenderCountry,
                remainingTroops = attackAction.attackerTroops - attackAction.attackerLosses - 1,
                movedTroops = 1,
            ),
            actionHistory = listOf(GameAction.EndDraft(actionIndex = 0)) + attacked.actions,
        )
        val updatedState = moved.gameState
        val moveAction = moved.actions.last() as GameAction.AdjustAttackMove
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertEquals(1, moveAction.movedTroops)
        assertEquals(1, currentState.map.getValue("b").troopCount)
        assertEquals(
            attackAction.attackerTroops - attackAction.attackerLosses - 1,
            currentState.map.getValue("a").troopCount,
        )
    }

    @Test
    fun `incorporateUpdate applies server projection fields`() {
        val gameState = testGameState()
        val serverMap = gameState.map + ("a" to gameState.map.getValue("a").copy(troopCount = 4))

        val updatedState = GameLogic.incorporateUpdate(
            gameState = gameState,
            update = GameStateUpdate(map = serverMap, resources = 2),
        )

        assertEquals(2, updatedState.playerResources)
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
        )
        val attacked = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = GameLogicDiceSequenceRandom(6, 6, 5),
        )
        val attackedState = attacked.gameState
        val fortify = GameLogic.applyAction(
            gameState = attackedState,
            mapConfig = testMapConfig(),
            action = GameAction.EndAttack(actionIndex = 2),
            actionHistory = listOf(GameAction.EndDraft(actionIndex = 0)) + attacked.actions,
        )
        val fortifyState = fortify.gameState

        val ended = GameLogic.endTurnWithActions(
            gameState = fortifyState,
            random = Random(1),
        )
        val nextPlayerState = ended.gameState

        assertEquals(listOf(card), nextPlayerState.player("0").cards)
        assertTrue(nextPlayerState.cardDeck.isEmpty())
        assertEquals(
            GameAction.EndTurn(
                actionIndex = 3,
                playerId = "0",
                nextPlayerId = "0",
                awardedCardId = card.id,
            ),
            ended.actions.single(),
        )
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
        ).withPlayerCards(
            0 to listOf(attackerCard),
            1 to defenderCards,
        )

        val applied = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = GameLogicDiceSequenceRandom(6, 6, 5),
        )
        val updatedState = applied.gameState

        assertEquals(listOf(attackerCard) + defenderCards, updatedState.player("0").cards)
        assertTrue(updatedState.player("1").cards.isEmpty())
        assertEquals(1, applied.actions.size)
        val resolvedAttack = applied.actions.single() as GameAction.AttackCountry
        assertTrue(resolvedAttack.conquered)
        assertEquals("1", resolvedAttack.killedPlayerId)
        assertEquals(defenderCards.map { it.id }, resolvedAttack.conquestCards)
        assertFalse(resolvedAttack.resumedDraft)
    }

    @Test
    fun `eliminating player with five cards returns attacker to draft`() {
        val attackerCards = List(3) { index ->
            RiskCard(id = "attacker:$index", symbol = RiskCardSymbol.Infantry, countryId = "a")
        }
        val defenderCards = List(2) { index ->
            RiskCard(id = "defender:$index", symbol = RiskCardSymbol.Cavalry, countryId = "b")
        }
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        ).withPlayerCards(
            0 to attackerCards,
            1 to defenderCards,
        )

        val applied = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = GameLogicDiceSequenceRandom(6, 6, 5),
        )
        val updatedState = applied.gameState
        val currentState = GameLogic.projectCurrentState(updatedState)

        val resolvedAttack = applied.actions.single() as GameAction.AttackCountry
        assertTrue(resolvedAttack.resumedDraft)
        assertEquals(defenderCards.map { it.id }, resolvedAttack.conquestCards)
        assertEquals("1", resolvedAttack.killedPlayerId)
        assertEquals(TurnPhase.Draft, currentState.phase)
        assertEquals(attackerCards + defenderCards, updatedState.player("0").cards)
        assertTrue(updatedState.player("1").cards.isEmpty())
    }

    @Test
    fun `trade cards adds draft resources country bonus discards cards and advances bonus`() {
        val cards = listOf(
            RiskCard(id = "infantry", symbol = RiskCardSymbol.Infantry, countryId = "a"),
            RiskCard(id = "cavalry", symbol = RiskCardSymbol.Cavalry, countryId = "b"),
            RiskCard(id = "artillery", symbol = RiskCardSymbol.Artillery, countryId = "c"),
        )
        val gameState = testGameState().withPlayerCards(0 to cards)

        val applied = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.TradeCards(
                actionIndex = 0,
                cardIds = cards.map { it.id },
            ),
        )
        val updatedState = applied.gameState
        val tradeAction = applied.actions.single() as GameAction.TradeCards
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertEquals(4, tradeAction.troopBonus)
        assertEquals(7, currentState.playerResources)
        assertEquals(5, currentState.map.getValue("a").troopCount)
        assertEquals(1, currentState.map.getValue("b").troopCount)
        assertEquals(3, currentState.map.getValue("c").troopCount)
        assertEquals(0, currentState.map.getValue("a").draftedTroops)
        assertEquals(0, currentState.map.getValue("c").draftedTroops)
        assertTrue(updatedState.player("0").cards.isEmpty())
        assertEquals(cards, updatedState.cardDiscards)
        assertEquals(6, updatedState.nextCardTradeBonus)
    }

    @Test
    fun `trade cards ignores wild cards for country bonus`() {
        val cards = listOf(
            RiskCard(id = "infantry", symbol = RiskCardSymbol.Infantry, countryId = "a"),
            RiskCard(id = "artillery", symbol = RiskCardSymbol.Artillery, countryId = "c"),
            RiskCard(id = "wild", symbol = RiskCardSymbol.Wild),
        )
        val gameState = testGameState().withPlayerCards(0 to cards)

        val updatedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.TradeCards(
                actionIndex = 0,
                cardIds = cards.map { it.id },
            ),
        ).gameState
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertEquals(5, currentState.map.getValue("a").troopCount)
        assertEquals(1, currentState.map.getValue("b").troopCount)
        assertEquals(3, currentState.map.getValue("c").troopCount)
        assertEquals(
            4,
            currentState.map.values.sumOf { country -> country.troopCount } -
                gameState.map.values.sumOf { country -> country.troopCount },
        )
    }

    @Test
    fun `draft cannot end while current player has five cards`() {
        val cards = List(5) { index ->
            RiskCard(id = "card:$index", symbol = RiskCardSymbol.Infantry, countryId = "country_$index")
        }
        val gameState = testGameState(startingResources = 0).withPlayerCards(0 to cards)

        val error = runCatching {
            endDraft(gameState)
        }.exceptionOrNull()

        assertErrorCode(ErrorCode.GAME_FORCED_CARD_TRADE_REQUIRED, error)
    }

    @Test
    fun `action index is validated before action phase`() {
        val gameState = testGameState(
            actions = listOf(
                GameAction.EndDraft(actionIndex = 0),
                GameAction.EndAttack(actionIndex = 1),
            ),
            startingResources = 0,
        )

        val error = runCatching {
            GameLogic.applyAction(
                gameState = gameState,
                mapConfig = testMapConfig(),
                action = GameAction.TradeCards(
                    actionIndex = 1,
                    cardIds = emptyList(),
                ),
            )
        }.exceptionOrNull()

        assertErrorCode(ErrorCode.GAME_INVALID_ACTION_INDEX, error)
    }

    @Test
    fun `phase is validated after action index passes`() {
        val gameState = testGameState(
            actions = listOf(
                GameAction.EndDraft(actionIndex = 0),
                GameAction.EndAttack(actionIndex = 1),
            ),
            startingResources = 0,
        )

        val error = runCatching {
            GameLogic.applyAction(
                gameState = gameState,
                mapConfig = testMapConfig(),
                action = GameAction.TradeCards(
                    actionIndex = 2,
                    cardIds = emptyList(),
                ),
            )
        }.exceptionOrNull()

        assertErrorCode(ErrorCode.GAME_INVALID_ACTION_PHASE, error)
    }

    @Test
    fun `fortify allows countries connected through ownership`() {
        val gameState = testGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 3),
                "b" to CountryState(ownerId = "0", troopCount = 1),
                "c" to CountryState(ownerId = "0", troopCount = 1),
            ),
            actions = listOf(
                GameAction.EndDraft(actionIndex = 0),
                GameAction.EndAttack(actionIndex = 1),
            ),
            startingResources = 0,
        )

        val targeted = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.TargetFortifyCountry(
                actionIndex = 2,
                sourceCountry = "a",
                targetCountry = "c",
            ),
        )
        val fortified = GameLogic.applyAction(
            gameState = targeted.gameState,
            mapConfig = testMapConfig(),
            action = GameAction.FortifyCountry(
                actionIndex = 3,
                sourceCountry = "a",
                targetCountry = "c",
            ),
            actionHistory = listOf(
                GameAction.EndDraft(actionIndex = 0),
                GameAction.EndAttack(actionIndex = 1),
            ) + targeted.actions,
        )
        val currentState = GameLogic.projectCurrentState(fortified.gameState)

        assertEquals(2, currentState.map.getValue("a").troopCount)
        assertEquals(2, currentState.map.getValue("c").troopCount)
    }
}

private fun testPlayers(vararg playerIds: Int): List<PlayerState> =
    playerIds.mapIndexed { index, playerId ->
        PlayerState(
            id = playerId.toString(),
            colorPaletteIndex = index,
        )
    }

private fun GameState.withPlayerCards(vararg cardsByPlayerId: Pair<Int, List<RiskCard>>): GameState {
    val cardsByPlayerIdMap = cardsByPlayerId.associate { (playerId, cards) -> playerId.toString() to cards }
    return copy(
        players = players.map { player ->
            cardsByPlayerIdMap[player.id]?.let { cards -> player.copy(cards = cards) } ?: player
        },
    )
}

@Suppress("SameParameterValue")
private fun assertFailsWithErrorCode(
    errorCode: ErrorCode,
    block: () -> Unit,
) {
    assertErrorCode(errorCode, runCatching(block).exceptionOrNull())
}

private fun assertErrorCode(
    errorCode: ErrorCode,
    error: Throwable?,
) {
    val errorCodeException = error as? ErrorCodeException
    assertNotNull(errorCodeException)
    assertEquals(errorCode, errorCodeException.errorCode)
}

private fun endDraft(gameState: GameState): GameState =
    GameLogic.applyAction(
        gameState = gameState,
        mapConfig = DefaultMapConfig.value,
        action = GameAction.EndDraft(gameState.nextActionIndex),
    ).gameState

private fun endAttack(gameState: GameState): GameState =
    GameLogic.applyAction(
        gameState = gameState,
        mapConfig = DefaultMapConfig.value,
        action = GameAction.EndAttack(gameState.nextActionIndex),
    ).gameState

private class GameLogicDiceSequenceRandom(
    vararg values: Int,
) : Random() {
    private val values = values.toList()
    private var index = 0

    override fun nextBits(bitCount: Int): Int =
        error("GameLogicDiceSequenceRandom only supports nextInt.")

    override fun nextInt(
        from: Int,
        until: Int,
    ): Int {
        val value = values.getOrElse(index++) { error("No die roll at index ${index - 1}.") }
        require(value in from..<until) { "Die roll $value is outside $from until $until." }
        return value
    }
}

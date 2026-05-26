package com.lithylabs.allies.game

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.ai.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*
import kotlin.test.*

class GameLogicTest {

    @Test
    fun `createInitialAction assigns every country and reaches troop target per player`() {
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
        val initialStep = GameLogic.createInitialAction(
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
        gameState.cardDeck.forEach { card ->
            assertEquals(card, RiskCardIds.parse(card.id))
        }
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
    fun `action entity strips local action comment`() {
        val action = GameAction.AdjustDraftTroops(
            actionIndex = 1,
            country = "a",
            numberTroops = 1,
            comment = "AI draft reason",
        )

        val entity = action.toEntity(gameId = "game-1")

        assertNull(entity.action.comment)
    }

    @Test
    fun `resolved attack preserves local action comment`() {
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        )
        val action = GameAction.AttackCountry(
            actionIndex = gameState.nextActionIndex,
            attackerCountry = "a",
            defenderCountry = "b",
            comment = "AI attack reason",
        )

        val applied = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = action,
            random = Random(1),
            previousAction = GameAction.EndDraft(actionIndex = 0),
        )

        assertEquals("AI attack reason", applied.action.comment)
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
    fun `risk card ids reconstruct country cards and reject legacy country ids`() {
        val cardId = RiskCardIds.country("country:a", RiskCardSymbol.Cavalry)
        val wildId = RiskCardIds.wild(1)

        assertEquals(
            RiskCard(id = cardId, symbol = RiskCardSymbol.Cavalry, countryId = "country:a"),
            RiskCardIds.parse(cardId),
        )
        assertEquals(
            RiskCard(id = wildId, symbol = RiskCardSymbol.Wild),
            RiskCardIds.parse(wildId),
        )
        assertNull(RiskCardIds.parse("country:a"))
    }

    @Test
    fun `createInitialAction fails when player owns more countries than troop target`() {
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
            GameLogic.createInitialAction(
                mapConfig = mapConfig,
                players = testPlayers(0, 1),
                initialTroopsPerPlayer = 2,
                random = Random(1),
            )
        }.exceptionOrNull()

        assertErrorCode(ErrorCode.GAME_INVALID_INITIAL_TROOPS, error)
    }

    @Test
    fun `createInitialAction requires at least two players`() {
        val error = runCatching {
            GameLogic.createInitialAction(
                mapConfig = testMapConfig(),
                players = testPlayers(0),
                random = Random(1),
            )
        }.exceptionOrNull()

        assertErrorCode(ErrorCode.GAME_INVALID_PLAYER_COUNT, error)
    }

    @Test
    fun `createInitialAction supports no more than six players`() {
        val error = runCatching {
            GameLogic.createInitialAction(
                mapConfig = testMapConfig(),
                players = testPlayers(0, 1, 2, 3, 4, 5, 6),
                random = Random(1),
            )
        }.exceptionOrNull()

        assertErrorCode(ErrorCode.GAME_INVALID_PLAYER_COUNT, error)
    }

    @Test
    fun `createInitialAction applies provided player controllers`() {
        val players = GamePlayerFactory.createPlayers(
            humanIds = listOf("0"),
            aiControllers = listOf(PlayerController.RandomAi),
            random = Random(1),
        )
        val gameState = GameLogic.createInitialAction(
            mapConfig = testMapConfig(),
            players = players,
            random = Random(1),
        ).gameState

        assertEquals(PlayerController.Human, gameState.player("0").controller)
        assertEquals(PlayerController.RandomAi, gameState.player("Ai0").controller)
        assertEquals("Player 0", gameState.player("0").name)
        assertTrue(gameState.player("Ai0").name.startsWith("Captain "))
    }

    @Test
    fun `createPlayers names jeffrey ai as major`() {
        val players = GamePlayerFactory.createPlayers(
            humanIds = listOf("0"),
            aiControllers = listOf(PlayerController.JeffreyAi),
            random = Random(1),
        )

        assertEquals(PlayerController.JeffreyAi, players.first { it.id == "Ai0" }.controller)
        assertTrue(players.first { it.id == "Ai0" }.name.startsWith("Major "))
    }

    @Test
    fun `random ai controllers pick random and jeffrey ai controllers`() {
        val controllers = GamePlayerFactory.randomAiControllers(
            count = 100,
            random = Random(1),
        )

        assertTrue(controllers.all { controller ->
            controller == PlayerController.RandomAi || controller == PlayerController.JeffreyAi
        })
        assertTrue(PlayerController.RandomAi in controllers)
        assertTrue(PlayerController.JeffreyAi in controllers)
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
        val currentState = GameProjector.projectCurrentState(updatedState)

        assertEquals(4, currentState.map.getValue("a").troopCount)
        assertEquals(2, currentState.playerResources)
        assertIs<GameAction.AdjustDraftTroops>(applied.action)
    }

    @Test
    fun `game view applier matches projected state for draft adjustment`() {
        val gameState = testGameState()
        val mapConfig = testMapConfig()
        val action = GameAction.AdjustDraftTroops(
            actionIndex = gameState.nextActionIndex,
            country = "a",
            numberTroops = 1,
        )

        val appliedState = GameActionApplier.applyAction(gameState, mapConfig, action)
        val appliedView = GameActionApplier.applyAction(
            gameView = GameProjector.projectView(gameState, viewerPlayerId = "0"),
            mapConfig = mapConfig,
            action = action,
        )

        assertEquals(GameProjector.projectView(appliedState, viewerPlayerId = "0"), appliedView)
    }

    @Test
    fun `game view applier matches projected state for phase transition`() {
        val gameState = testGameState(startingResources = 0)
        val mapConfig = testMapConfig()
        val action = GameAction.EndDraft(actionIndex = gameState.nextActionIndex)

        val appliedState = GameActionApplier.applyAction(gameState, mapConfig, action)
        val appliedView = GameActionApplier.applyAction(
            gameView = GameProjector.projectView(gameState, viewerPlayerId = "0"),
            mapConfig = mapConfig,
            action = action,
        )

        assertEquals(GameProjector.projectView(appliedState, viewerPlayerId = "0"), appliedView)
    }

    @Test
    fun `game view reverse applier restores draft adjustment`() {
        val gameState = testGameState()
        val gameView = GameProjector.projectView(gameState, viewerPlayerId = "0")
        val action = GameAction.AdjustDraftTroops(
            actionIndex = gameState.nextActionIndex,
            country = "a",
            numberTroops = 1,
        )
        val appliedView = GameActionApplier.applyAction(gameView, testMapConfig(), action)

        val reversedView = GameActionApplier.reverseApplyAction(appliedView, action)

        assertEquals(gameView, reversedView)
    }

    @Test
    fun `game view reverse applier restores conquered attack map`() {
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        )
        val gameView = GameProjector.projectView(gameState, viewerPlayerId = "0")
        val action = GameAction.AttackCountry(
            actionIndex = gameState.nextActionIndex,
            attackerCountry = "a",
            defenderCountry = "b",
            attackerTroops = 3,
            defenderTroops = 1,
            attackerLosses = 0,
            defenderLosses = 1,
            conquered = true,
            movedTroops = 2,
            defenderOwnerId = "1",
        )
        val appliedView = GameActionApplier.applyAction(gameView, testMapConfig(), action)

        val reversedView = GameActionApplier.reverseApplyAction(appliedView, action)

        assertEquals(gameView.map, reversedView?.map)
        assertEquals(gameView.phase, reversedView?.phase)
        assertEquals(gameView.nextActionIndex, reversedView?.nextActionIndex)
    }

    @Test
    fun `game view reverse applier restores attack display when conquest cards moved`() {
        val defenderCards = listOf(
            RiskCard(id = RiskCardIds.country("b", RiskCardSymbol.Cavalry), symbol = RiskCardSymbol.Cavalry, countryId = "b"),
            RiskCard(id = RiskCardIds.country("c", RiskCardSymbol.Artillery), symbol = RiskCardSymbol.Artillery, countryId = "c"),
        )
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        ).withPlayerCards(1 to defenderCards)
        val gameView = GameProjector.projectView(gameState, viewerPlayerId = "0")
        val action = GameAction.AttackCountry(
            actionIndex = gameState.nextActionIndex,
            attackerCountry = "a",
            defenderCountry = "b",
            attackerTroops = 3,
            defenderTroops = 1,
            attackerLosses = 0,
            defenderLosses = 1,
            conquered = true,
            movedTroops = 2,
            defenderOwnerId = "1",
            killedPlayerId = "1",
            conquestCards = defenderCards.map(RiskCard::id),
            resumedDraft = true,
            playerId = "0",
        )
        val appliedView = GameActionApplier.applyAction(gameView, testMapConfig(), action)

        val reversedView = GameActionApplier.reverseApplyAction(appliedView, action)

        assertEquals(gameView.map, reversedView?.map)
        assertEquals(TurnPhase.Attack, reversedView?.phase)
        assertEquals(gameView.players, reversedView?.players)
    }

    @Test
    fun `game view reverse applier restores end draft phase for display`() {
        val gameState = testGameState(startingResources = 0)
        val gameView = GameProjector.projectView(gameState, viewerPlayerId = "0").copy(
            map = mapOf(
                "a" to CountryView(ownerId = "0", troopCount = 5, draftedTroops = 2),
                "b" to CountryView(ownerId = "1", troopCount = 1),
                "c" to CountryView(ownerId = "0", troopCount = 3),
            ),
        )
        val action = GameAction.EndDraft(actionIndex = gameState.nextActionIndex)
        val appliedView = GameActionApplier.applyAction(gameView, testMapConfig(), action)

        val reversedView = GameActionApplier.reverseApplyAction(appliedView, action)

        assertEquals(TurnPhase.Draft, reversedView?.phase)
        assertEquals(0, reversedView?.map?.getValue("a")?.draftedTroops)
        assertEquals(appliedView.map, reversedView?.map)
    }

    @Test
    fun `game view reverse applier restores end turn display`() {
        val awardedCard = RiskCard(id = RiskCardIds.country("a", RiskCardSymbol.Infantry), symbol = RiskCardSymbol.Infantry, countryId = "a")
        val gameState = testGameState(
            actions = listOf(
                GameAction.EndDraft(actionIndex = 0),
                GameAction.EndAttack(actionIndex = 1),
            ),
            startingResources = 0,
        ).copy(
            playerConquered = true,
            cardDeck = listOf(awardedCard),
        )
        val gameView = GameProjector.projectView(gameState, viewerPlayerId = "0")
        val action = GameAction.EndTurn(
            actionIndex = gameState.nextActionIndex,
            playerId = "0",
            nextPlayerId = "1",
            awardedCardId = awardedCard.id,
        )
        val appliedView = GameActionApplier.applyAction(gameView, testMapConfig(), action)

        val reversedView = GameActionApplier.reverseApplyAction(appliedView, action)

        assertEquals("0", reversedView?.currentPlayerId)
        assertEquals(TurnPhase.Fortify, reversedView?.phase)
        assertEquals(gameView.turnIndex, reversedView?.turnIndex)
        assertEquals(gameView.roundNumber, reversedView?.roundNumber)
        assertEquals(gameView.players, reversedView?.players)
        assertEquals(gameView.visibleCards, reversedView?.visibleCards)
        assertEquals(gameView.nextActionIndex, reversedView?.nextActionIndex)
        assertEquals(0, reversedView?.resources)
        assertEquals(0, reversedView?.resourceGain)
        assertTrue(reversedView?.conqueredCountryThisTurn == true)
    }

    @Test
    fun `game view reverse applier restores end turn wrapped round for display`() {
        val gameState = testGameState(
            actions = listOf(
                GameAction.EndDraft(actionIndex = 0),
                GameAction.EndAttack(actionIndex = 1),
            ),
            startingResources = 0,
        ).copy(
            currentPlayerId = "1",
            turnIndex = 1,
            roundNumber = 1,
        )
        val gameView = GameProjector.projectView(gameState, viewerPlayerId = "1")
        val action = GameAction.EndTurn(
            actionIndex = gameState.nextActionIndex,
            playerId = "1",
            nextPlayerId = "0",
        )
        val appliedView = GameActionApplier.applyAction(gameView, testMapConfig(), action)

        val reversedView = GameActionApplier.reverseApplyAction(appliedView, action)

        assertEquals("1", reversedView?.currentPlayerId)
        assertEquals(TurnPhase.Fortify, reversedView?.phase)
        assertEquals(1, reversedView?.turnIndex)
        assertEquals(1, reversedView?.roundNumber)
    }

    @Test
    fun `game view reverse applier restores trade cards from card ids`() {
        val cards = listOf(
            RiskCard(id = RiskCardIds.country("a", RiskCardSymbol.Infantry), symbol = RiskCardSymbol.Infantry, countryId = "a"),
            RiskCard(id = RiskCardIds.country("b", RiskCardSymbol.Cavalry), symbol = RiskCardSymbol.Cavalry, countryId = "b"),
            RiskCard(id = RiskCardIds.country("c", RiskCardSymbol.Artillery), symbol = RiskCardSymbol.Artillery, countryId = "c"),
        )
        val gameState = testGameState().withPlayerCards(0 to cards)
            .copy(nextCardTradeBonus = 6)
        val gameView = GameProjector.projectView(gameState, viewerPlayerId = "0")
        val action = GameAction.TradeCards(
            actionIndex = gameState.nextActionIndex,
            cardIds = cards.map(RiskCard::id),
            troopBonus = 6,
        )
        val appliedView = GameActionApplier.applyAction(gameView, testMapConfig(), action)

        val reversedView = GameActionApplier.reverseApplyAction(appliedView, action)

        assertEquals(gameView, reversedView)
    }

    @Test
    fun `game view applier keeps opponent visible cards private during trade`() {
        val tradedCards = listOf(
            RiskCard(id = RiskCardIds.country("a", RiskCardSymbol.Infantry), symbol = RiskCardSymbol.Infantry, countryId = "a"),
            RiskCard(id = RiskCardIds.country("b", RiskCardSymbol.Cavalry), symbol = RiskCardSymbol.Cavalry, countryId = "b"),
            RiskCard(id = RiskCardIds.country("c", RiskCardSymbol.Artillery), symbol = RiskCardSymbol.Artillery, countryId = "c"),
        )
        val viewerCards = listOf(
            RiskCard(id = RiskCardIds.country("viewer", RiskCardSymbol.Infantry), symbol = RiskCardSymbol.Infantry, countryId = "viewer"),
        )
        val gameState = testGameState().withPlayerCards(
            0 to tradedCards,
            1 to viewerCards,
        )
        val action = GameAction.TradeCards(
            actionIndex = gameState.nextActionIndex,
            cardIds = tradedCards.map(RiskCard::id),
            troopBonus = gameState.nextCardTradeBonus,
            playerId = "0",
        )

        val appliedState = GameActionApplier.applyAction(gameState, testMapConfig(), action)
        val appliedView = GameActionApplier.applyAction(
            gameView = GameProjector.projectView(gameState, viewerPlayerId = "1"),
            mapConfig = testMapConfig(),
            action = action,
        )

        assertEquals(GameProjector.projectView(appliedState, viewerPlayerId = "1"), appliedView)
        assertEquals(viewerCards, appliedView.visibleCards)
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
            previousAction = drafted.action,
        )
        val currentState = GameProjector.projectCurrentState(refunded.gameState)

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
        val nextPlayerState = endTurn(fortifyState)

        assertEquals(TurnPhase.Attack, GameProjector.projectCurrentState(attackState).phase)
        assertEquals(TurnPhase.Fortify, GameProjector.projectCurrentState(fortifyState).phase)
        val currentState = GameProjector.projectCurrentState(nextPlayerState)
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
        val currentState = GameProjector.projectCurrentState(updatedState)

        assertEquals("1", currentState.currentPlayerId)
        assertEquals(TurnPhase.Draft, currentState.phase)
    }

    @Test
    fun `jeffrey ai drafts an action through ai adapter`() {
        val gameState = testGameState(startingResources = 1).copy(
            players = listOf(
                PlayerState(
                    id = "0",
                    colorPaletteIndex = 0,
                    controller = PlayerController.JeffreyAi,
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

        val action = jeffreyAiFirstAction(
            gameState = gameState,
            mapConfig = mapConfig,
            random = Random(1),
        )

        assertTrue(action is GameAction.AdjustDraftTroops)
        assertEquals(0, action.actionIndex)
    }

    @Test
    fun `game play service advances jeffrey ai after human ends turn`() {
        val gameState = testGameState(startingResources = 0).copy(
            players = listOf(
                PlayerState(
                    id = "0",
                    colorPaletteIndex = 0,
                    controller = PlayerController.Human,
                ),
                PlayerState(
                    id = "1",
                    colorPaletteIndex = 1,
                    controller = PlayerController.JeffreyAi,
                ),
            ),
        )
        val attackState = endDraft(gameState)
        val fortifyState = endAttack(attackState)
        val gameId = "game"
        val gameStore = InMemoryGameStore()
        gameStore.createGame(
            game = GameEntity(
                id = gameId,
                lastActionIndex = fortifyState.nextActionIndex - 1,
                initialGameState = gameState,
                currentGameState = fortifyState,
            ),
            actions = listOf(GameAction.EndAttack(attackState.nextActionIndex).toEntity(gameId)),
        )
        val gamePlayService = GamePlayService(
            gameStore = gameStore,
            mapConfigForGame = { testMapConfig() },
        )

        val result = gamePlayService.submitAction(
            gameId = gameId,
            action = GameAction.EndTurn(fortifyState.nextActionIndex),
        )

        assertTrue(result.aiActions.isNotEmpty())
        assertTrue(result.aiActions.all { applied -> applied.action.playerId == "1" })
    }

    @Test
    fun `game play service falls back to random ai when configured ai fails`() {
        val gameState = testGameState(startingResources = 0).copy(
            players = listOf(
                PlayerState(
                    id = "0",
                    colorPaletteIndex = 0,
                    controller = PlayerController.Human,
                ),
                PlayerState(
                    id = "1",
                    colorPaletteIndex = 1,
                    controller = PlayerController.JeffreyAi,
                ),
            ),
        )
        val attackState = endDraft(gameState)
        val fortifyState = endAttack(attackState)
        val gameId = "game"
        val gameStore = InMemoryGameStore()
        gameStore.createGame(
            game = GameEntity(
                id = gameId,
                lastActionIndex = fortifyState.nextActionIndex - 1,
                initialGameState = gameState,
                currentGameState = fortifyState,
            ),
            actions = listOf(GameAction.EndAttack(attackState.nextActionIndex).toEntity(gameId)),
        )
        val gamePlayService = GamePlayService(
            gameStore = gameStore,
            mapConfigForGame = { testMapConfig() },
            aiForController = { _, _ -> FailingAi },
            debugStopOnAiFailure = false,
        )

        val result = gamePlayService.submitAction(
            gameId = gameId,
            action = GameAction.EndTurn(fortifyState.nextActionIndex),
        )

        assertTrue(result.submittedAction.action is GameAction.EndTurn)
        assertTrue(result.aiActions.isNotEmpty())
        assertTrue(result.aiActions.all { applied -> applied.action.playerId == "1" })
        assertTrue(result.aiActions.last().action is GameAction.EndTurn)
    }

    @Test
    fun `game play service fallback starts from original ai state after partial configured ai turn fails`() {
        val gameState = testGameState(startingResources = 0).copy(
            players = listOf(
                PlayerState(
                    id = "0",
                    colorPaletteIndex = 0,
                    controller = PlayerController.Human,
                ),
                PlayerState(
                    id = "1",
                    colorPaletteIndex = 1,
                    controller = PlayerController.JeffreyAi,
                ),
            ),
        )
        val attackState = endDraft(gameState)
        val fortifyState = endAttack(attackState)
        val gameId = "game"
        val gameStore = InMemoryGameStore()
        gameStore.createGame(
            game = GameEntity(
                id = gameId,
                lastActionIndex = fortifyState.nextActionIndex - 1,
                initialGameState = gameState,
                currentGameState = fortifyState,
            ),
            actions = listOf(GameAction.EndAttack(attackState.nextActionIndex).toEntity(gameId)),
        )
        val gamePlayService = GamePlayService(
            gameStore = gameStore,
            mapConfigForGame = { testMapConfig() },
            aiForController = { _, _ -> FailingAfterFirstActionAi() },
            debugStopOnAiFailure = false,
        )

        val submittedEndTurnIndex = fortifyState.nextActionIndex
        val result = gamePlayService.submitAction(
            gameId = gameId,
            action = GameAction.EndTurn(submittedEndTurnIndex),
        )

        assertTrue(result.submittedAction.action is GameAction.EndTurn)
        assertTrue(result.aiActions.isNotEmpty())
        assertEquals(submittedEndTurnIndex + 1, result.aiActions.first().action.actionIndex)
        assertTrue(result.aiActions.first().action is GameAction.AdjustDraftTroops)
        assertTrue(result.aiActions.all { applied -> applied.action.playerId == "1" })
    }

    @Test
    fun `game play service can persist failed ai action with previous state for debug`() {
        val gameState = testGameState(startingResources = 0).copy(
            players = listOf(
                PlayerState(
                    id = "0",
                    colorPaletteIndex = 0,
                    controller = PlayerController.Human,
                ),
                PlayerState(
                    id = "1",
                    colorPaletteIndex = 1,
                    controller = PlayerController.JeffreyAi,
                ),
            ),
        )
        val attackState = endDraft(gameState)
        val fortifyState = endAttack(attackState)
        val gameId = "game"
        val gameStore = InMemoryGameStore()
        gameStore.createGame(
            game = GameEntity(
                id = gameId,
                lastActionIndex = fortifyState.nextActionIndex - 1,
                initialGameState = gameState,
                currentGameState = fortifyState,
            ),
            actions = listOf(GameAction.EndAttack(attackState.nextActionIndex).toEntity(gameId)),
        )
        val gamePlayService = GamePlayService(
            gameStore = gameStore,
            mapConfigForGame = { testMapConfig() },
            aiForController = { _, _ -> BadTradeCardsAi() },
            debugStopOnAiFailure = true,
        )

        val submittedEndTurnIndex = fortifyState.nextActionIndex
        val result = gamePlayService.submitAction(
            gameId = gameId,
            action = GameAction.EndTurn(submittedEndTurnIndex),
        )

        val failedAction = result.aiActions.single()
        assertTrue(failedAction.action is GameAction.TradeCards)
        assertEquals(submittedEndTurnIndex + 1, failedAction.action.actionIndex)
        assertEquals(result.submittedAction.gameState, failedAction.gameState)
        assertEquals(result.submittedAction.gameState, gameStore.getGame(gameId).currentGameState)
        assertEquals(failedAction.action.actionIndex, gameStore.getGame(gameId).lastActionIndex)
        assertEquals(
            listOf(
                attackState.nextActionIndex,
                submittedEndTurnIndex,
                submittedEndTurnIndex + 1,
            ),
            gameStore.getActions(gameId).map(GameActionEntity::actionIndex),
        )
    }

    @Test
    fun `jeffrey ai ends attack when no card attack is strong enough`() {
        val attackState = endDraft(
            testGameState(
                startingResources = 0,
                countries = linkedMapOf(
                    "a" to CountryState(ownerId = "0", troopCount = 2),
                    "b" to CountryState(ownerId = "1", troopCount = 10),
                    "c" to CountryState(ownerId = "0", troopCount = 1),
                ),
            ).copy(
                players = listOf(
                    PlayerState(
                        id = "0",
                        colorPaletteIndex = 0,
                        controller = PlayerController.JeffreyAi,
                    ),
                    PlayerState(
                        id = "1",
                        colorPaletteIndex = 1,
                    ),
                ),
            )
        )
        val aiActionsThisTurn = listOf(
            GameAction.AttackCountry(actionIndex = 1, attackerCountry = "a", defenderCountry = "b"),
            GameAction.AttackCountry(actionIndex = 2, attackerCountry = "a", defenderCountry = "b"),
            GameAction.AttackCountry(actionIndex = 3, attackerCountry = "a", defenderCountry = "b"),
        )

        val action = jeffreyAiFirstAction(
            gameState = attackState,
            mapConfig = testMapConfig(),
            random = Random(1),
            aiActionsThisTurn = aiActionsThisTurn,
        )

        assertTrue(action is GameAction.EndAttack)
        assertEquals(attackState.nextActionIndex, action.actionIndex)
    }

    @Test
    fun `jeffrey ai trades cards before forced draft`() {
        val cards = listOf(
            RiskCard(
                id = RiskCardIds.country("a", RiskCardSymbol.Infantry),
                symbol = RiskCardSymbol.Infantry,
                countryId = "a",
            ),
            RiskCard(
                id = RiskCardIds.country("b", RiskCardSymbol.Cavalry),
                symbol = RiskCardSymbol.Cavalry,
                countryId = "b",
            ),
            RiskCard(
                id = RiskCardIds.country("c", RiskCardSymbol.Artillery),
                symbol = RiskCardSymbol.Artillery,
                countryId = "c",
            ),
            RiskCard(
                id = RiskCardIds.wild(1),
                symbol = RiskCardSymbol.Wild,
            ),
            RiskCard(
                id = RiskCardIds.wild(2),
                symbol = RiskCardSymbol.Wild,
            ),
        )
        val gameState = testGameState(startingResources = 3)
            .copy(
                players = listOf(
                    PlayerState(
                        id = "0",
                        colorPaletteIndex = 0,
                        controller = PlayerController.JeffreyAi,
                        cards = cards,
                    ),
                    PlayerState(
                        id = "1",
                        colorPaletteIndex = 1,
                    ),
                ),
            )

        val action = jeffreyAiFirstAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            random = Random(1),
        )

        assertTrue(action is GameAction.TradeCards)
        assertEquals(cards.take(3).map(RiskCard::id), action.cardIds)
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
        val nextPlayerState = endTurn(fortifyState, mapConfig = mapConfig)
        val currentState = GameProjector.projectCurrentState(nextPlayerState)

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
        val attackAction = applied.action as GameAction.AttackCountry
        val currentState = GameProjector.projectCurrentState(updatedState)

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
        assertEquals("1", attackAction.defenderOwnerId)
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
        val attackAction = applied.action as GameAction.AttackCountry
        val currentState = GameProjector.projectCurrentState(updatedState)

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

        val attackAction = attacked.action as GameAction.AttackCountry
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
            previousAction = attacked.action,
        )
        val updatedState = moved.gameState
        val moveAction = moved.action as GameAction.AdjustAttackMove
        val currentState = GameProjector.projectCurrentState(updatedState)

        assertEquals(1, moveAction.movedTroops)
        assertEquals(1, currentState.map.getValue("b").troopCount)
        assertEquals(
            attackAction.attackerTroops - attackAction.attackerLosses - 1,
            currentState.map.getValue("a").troopCount,
        )
    }

    @Test
    fun `conquered moved troops can be adjusted after resumed draft elimination`() {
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
        val attackAction = (attacked.action as GameAction.AttackCountry).copy(resumedDraft = true)
        val resumedDraftState = GameActionApplier.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = attackAction,
        )

        val moved = GameLogic.applyAction(
            gameState = resumedDraftState,
            mapConfig = testMapConfig(),
            action = GameAction.AdjustAttackMove(
                actionIndex = 2,
                attackerCountry = attackAction.attackerCountry,
                defenderCountry = attackAction.defenderCountry,
                remainingTroops = attackAction.attackerTroops - attackAction.attackerLosses - 1,
                movedTroops = 1,
            ),
            previousAction = attackAction,
        )
        val currentState = GameProjector.projectCurrentState(moved.gameState)

        assertEquals(TurnPhase.Draft, currentState.phase)
        assertEquals(1, currentState.map.getValue("b").troopCount)
        assertEquals(
            attackAction.attackerTroops - attackAction.attackerLosses - 1,
            currentState.map.getValue("a").troopCount,
        )
    }

    @Test
    fun `conquering during attack awards one card at end of turn`() {
        val card = RiskCard(id = RiskCardIds.country("a", RiskCardSymbol.Infantry), symbol = RiskCardSymbol.Infantry, countryId = "a")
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
            previousAction = attacked.action,
        )
        val fortifyState = fortify.gameState

        val ended = GameLogic.applyAction(
            gameState = fortifyState,
            mapConfig = DefaultMapConfig.value,
            action = GameAction.EndTurn(actionIndex = fortifyState.nextActionIndex),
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
            ended.action,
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
        val resolvedAttack = applied.action as GameAction.AttackCountry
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
        val currentState = GameProjector.projectCurrentState(updatedState)

        val resolvedAttack = applied.action as GameAction.AttackCountry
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
            RiskCard(id = RiskCardIds.country("a", RiskCardSymbol.Infantry), symbol = RiskCardSymbol.Infantry, countryId = "a"),
            RiskCard(id = RiskCardIds.country("b", RiskCardSymbol.Cavalry), symbol = RiskCardSymbol.Cavalry, countryId = "b"),
            RiskCard(id = RiskCardIds.country("c", RiskCardSymbol.Artillery), symbol = RiskCardSymbol.Artillery, countryId = "c"),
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
        val tradeAction = applied.action as GameAction.TradeCards
        val currentState = GameProjector.projectCurrentState(updatedState)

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
            RiskCard(id = RiskCardIds.country("a", RiskCardSymbol.Infantry), symbol = RiskCardSymbol.Infantry, countryId = "a"),
            RiskCard(id = RiskCardIds.country("c", RiskCardSymbol.Artillery), symbol = RiskCardSymbol.Artillery, countryId = "c"),
            RiskCard(id = RiskCardIds.wild(0), symbol = RiskCardSymbol.Wild),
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
        val currentState = GameProjector.projectCurrentState(updatedState)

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
            previousAction = targeted.action,
        )
        val currentState = GameProjector.projectCurrentState(fortified.gameState)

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

private fun jeffreyAiFirstAction(
    gameState: GameState,
    mapConfig: MapConfig,
    random: Random,
    aiActionsThisTurn: List<GameAction> = emptyList(),
): GameAction {
    val playerId = gameState.currentPlayerId
    val latestAction = aiActionsThisTurn.lastOrNull()
        ?: GameAction.StartGame(
            actionIndex = (gameState.nextActionIndex - 1).coerceAtLeast(0),
            playerId = playerId,
        )
    val ai = JeffreyAi(
        config = AiConfig(
            gameId = "test",
            playerId = playerId,
            mapConfig = mapConfig,
            random = random,
        ),
        memory = JeffreyMemory(
            lastKnownActionIndex = latestAction.actionIndex,
            playerId = playerId,
        ),
        context = JeffreyAiContext(
            phase = gameState.phase,
            nextActionIndex = gameState.nextActionIndex,
            attackActionsThisTurn = aiActionsThisTurn.count { action -> action is GameAction.AttackCountry },
        ),
    )
    ai.seed(
        AiSeed(
            gameState = gameState,
            lastAction = latestAction,
            memory = null,
            actionHistory = aiActionsThisTurn,
        )
    )
    return ai.firstAction()
}

private fun endAttack(gameState: GameState): GameState =
    GameLogic.applyAction(
        gameState = gameState,
        mapConfig = DefaultMapConfig.value,
        action = GameAction.EndAttack(gameState.nextActionIndex),
    ).gameState

private fun endTurn(
    gameState: GameState,
    mapConfig: MapConfig = DefaultMapConfig.value,
): GameState =
    GameLogic.applyAction(
        gameState = gameState,
        mapConfig = mapConfig,
        action = GameAction.EndTurn(actionIndex = gameState.nextActionIndex),
    ).gameState

private object FailingAi : Ai {
    override fun seed(input: AiSeed) {
        error("configured ai failed during seed")
    }

    override fun firstAction(): GameAction =
        error("configured ai failed during firstAction")

    override fun nextAction(
        gameState: GameState,
        lastAction: GameAction,
    ): GameAction =
        error("configured ai failed during nextAction")
}

private class FailingAfterFirstActionAi : Ai {
    private lateinit var gameState: GameState

    override fun seed(input: AiSeed) {
        gameState = input.gameState
    }

    override fun firstAction(): GameAction {
        val countryId = gameState.map.entries
            .first { (_, country) -> country.ownerId == gameState.currentPlayerId }
            .key
        return GameAction.AdjustDraftTroops(
            actionIndex = gameState.nextActionIndex,
            country = countryId,
            numberTroops = 1,
            playerId = gameState.currentPlayerId,
        )
    }

    override fun nextAction(
        gameState: GameState,
        lastAction: GameAction,
    ): GameAction =
        error("configured ai failed after applying first action")
}

private class BadTradeCardsAi : Ai {
    private lateinit var gameState: GameState

    override fun seed(input: AiSeed) {
        gameState = input.gameState
    }

    override fun firstAction(): GameAction =
        GameAction.TradeCards(
            actionIndex = gameState.nextActionIndex,
            cardIds = listOf(
                RiskCardIds.country("eastern_australia", RiskCardSymbol.Infantry),
                RiskCardIds.country("western_australia", RiskCardSymbol.Cavalry),
                RiskCardIds.country("indonesia", RiskCardSymbol.Artillery),
            ),
            playerId = gameState.currentPlayerId,
        )

    override fun nextAction(
        gameState: GameState,
        lastAction: GameAction,
    ): GameAction =
        error("BadTradeCardsAi should stop after failed first action")
}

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

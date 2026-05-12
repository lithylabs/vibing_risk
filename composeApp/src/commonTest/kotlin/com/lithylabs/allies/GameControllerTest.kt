package com.lithylabs.allies

import com.lithylabs.allies.compose.screens.app.*
import com.lithylabs.allies.compose.screens.game.*
import com.lithylabs.allies.compose.screens.game.hud.*
import com.lithylabs.allies.compose.screens.game.map.*
import com.lithylabs.allies.local.eventbus.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class GameControllerTest {

    @Test
    fun `controller shows ready after player changes`() = runTest {
        val harness = GameControllerHarness(
            gameClient = handoffGameClient(),
            gameId = "test",
            playerIds = listOf("0", "1"),
        )

        harness.endPhase()
        harness.endPhase()
        harness.endPhase()
        runCurrent()

        val nextSessionState = harness.sessionController.state.value
        assertEquals("1", nextSessionState.playerId)
        assertEquals("1", nextSessionState.displayedView.playerId)
        assertTrue(nextSessionState.replayState is ReplayState.Ready)
        assertEquals(SwitchOverlayState.Ready(playerId = "1"), harness.hudController.state.value.switchOverlayState)
    }

    @Test
    fun `controller applies updates through joined service state`() = runTest {
        val initialState = testGameState(startingResources = 3)
        val draftState = initialState.copy(
            map = initialState.map + ("a" to CountryState(ownerId = "0", troopCount = 4)),
            playerResources = 2,
        )
        val joinedState = JoinedGameState(
            gameId = "test",
            mapConfig = testMapConfig(),
            initialSteps = listOf(step(initialStartGame(initialState), initialState, 0)),
        )
        val gameClient = FakeGameClient(
            joinedStatesByPlayerId = mapOf(
                "0" to joinedState,
                "1" to JoinedGameState(
                    gameId = "test",
                    mapConfig = testMapConfig(),
                    initialSteps = listOf(step(initialStartGame(initialState), initialState, 1)),
                ),
            ),
        ) { action, updateListener ->
            if (action !is GameAction.AdjustDraftTroops) {
                error("unsupported")
            }
            updateListener.onUpdate("0", listOf(step(action, draftState, 0)))
            updateListener.onUpdate("1", listOf(step(action, draftState, 1)))
            null
        }
        val harness = GameControllerHarness(
            gameClient = gameClient,
            gameId = "test",
            playerIds = listOf("0", "1"),
        )
        val initialActionsReference = harness.sessionController.state.value.allActionsReference

        harness.controller.submitAction(
            GameAction.AdjustDraftTroops(
                actionIndex = 1,
                country = "a",
                numberTroops = 1,
            )
        )
        runCurrent()

        assertEquals(4, harness.sessionController.state.value.displayedView.map.getValue("a").troopCount)
        assertEquals(2, harness.sessionController.state.value.displayedView.resources)
        assertSame(initialActionsReference, harness.sessionController.state.value.allActionsReference)
        assertEquals(1, harness.sessionController.state.value.latestActionIndex)
    }

    @Test
    fun `conquer clears stale attack target and selects conquered country`() = runTest {
        val initialState = testGameState(startingResources = 0).copy(phase = TurnPhase.Attack)
        val conqueredState = initialState.copy(
            map = initialState.map +
                ("a" to CountryState(ownerId = "0", troopCount = 2)) +
                ("b" to CountryState(ownerId = "0", troopCount = 1)),
        )
        val joinedState = JoinedGameState(
            gameId = "test",
            mapConfig = testMapConfig(),
            initialSteps = listOf(step(initialStartGame(initialState), initialState, 0)),
        )
        val gameClient = FakeGameClient(joinedState) { action, updateListener ->
            if (action !is GameAction.AttackCountry) {
                error("unsupported")
            }
            updateListener.onUpdate(
                "0",
                listOf(
                    step(
                        action.copy(
                            attackerCountry = "a",
                            defenderCountry = "b",
                            conquered = true,
                            movedTroops = 2,
                            attackerTroops = 3,
                        ),
                        conqueredState,
                        0,
                    )
                )
            )
            null
        }
        val harness = GameControllerHarness(
            gameClient = gameClient,
            gameId = "test",
            playerIds = listOf("0"),
        )

        harness.mapController.clickCountry("a", isDoubleClick = false)
        harness.mapController.clickCountry("b", isDoubleClick = true)
        runCurrent()

        val mapState = harness.mapController.state.value
        assertEquals("b", mapState.selectedCountry)
        assertNull(mapState.targetCountry)
    }

    @Test
    fun `targeted attack shows combat odds overlay`() {
        val initialState = testGameState(startingResources = 0).copy(phase = TurnPhase.Attack)
        val joinedState = JoinedGameState(
            gameId = "test",
            mapConfig = testMapConfig(),
            initialSteps = listOf(step(initialStartGame(initialState), initialState, 0)),
        )
        val gameClient = FakeGameClient(joinedState) { action, _ ->
            if (action !is GameAction.TargetCountry) {
                error("unsupported")
            }
            null
        }
        val harness = GameControllerHarness(
            gameClient = gameClient,
            gameId = "test",
            playerIds = listOf("0"),
        )

        harness.mapController.clickCountry("a", isDoubleClick = false)
        harness.mapController.clickCountry("b", isDoubleClick = false)

        val combatOverlay = harness.hudController.state.value.combatOverlay as CombatOverlayState.Odds
        assertEquals("A", combatOverlay.attackerCountryName)
        assertEquals("B", combatOverlay.defenderCountryName)
        assertTrue(combatOverlay.percentWin > 0.0)
    }

    @Test
    fun `completed attack shows combat result overlay`() {
        val initialState = testGameState(startingResources = 0).copy(phase = TurnPhase.Attack)
        val attack = GameAction.AttackCountry(
            actionIndex = 1,
            attackerCountry = "a",
            defenderCountry = "b",
            winProbability = 0.76,
            attackerLosses = 1,
            defenderLosses = 1,
            conquered = true,
        )
        val joinedState = JoinedGameState(
            gameId = "test",
            mapConfig = testMapConfig(),
            initialSteps = listOf(
                step(initialStartGame(initialState), initialState, 0),
                step(attack, initialState, 0),
            ),
        )
        val harness = GameControllerHarness(
            gameClient = FakeGameClient(joinedState) { _, _ -> null },
            gameId = "test",
            playerIds = listOf("0"),
        )

        val combatOverlay = harness.hudController.state.value.combatOverlay as CombatOverlayState.Result
        assertEquals("A", combatOverlay.attackerCountryName)
        assertEquals("B", combatOverlay.defenderCountryName)
        assertTrue(combatOverlay.attackerWon)
        assertEquals(76.0, combatOverlay.percentWin)
        assertEquals(1, combatOverlay.attackerLosses)
        assertEquals(1, combatOverlay.defenderLosses)
    }

    @Test
    fun `controller reset replaces session state and clears local selection`() = runTest {
        val initialState = testGameState(startingResources = 0).copy(phase = TurnPhase.Fortify)
        val resetState = initialState.copy(
            map = initialState.map + ("a" to CountryState(ownerId = "0", troopCount = 5)),
        )
        val joinedState = JoinedGameState(
            gameId = "test",
            mapConfig = testMapConfig(),
            initialSteps = listOf(step(initialStartGame(initialState), initialState, 0)),
        )
        val gameClient = FakeGameClient(joinedState) { action, updateListener ->
            updateListener.onReset("0", listOf(step(action, resetState, 0)))
            action
        }
        val harness = GameControllerHarness(
            gameClient = gameClient,
            gameId = "test",
            playerIds = listOf("0"),
        )
        val initialActionsReference = harness.sessionController.state.value.allActionsReference
        runCurrent()

        harness.mapController.clickCountry("a", isDoubleClick = false)
        assertEquals("a", harness.mapController.state.value.selectedCountry)

        harness.controller.submitAction(GameAction.EndAttack(actionIndex = 1))
        runCurrent()

        assertNull(harness.mapController.state.value.selectedCountry)
        assertEquals(5, harness.sessionController.state.value.displayedView.map.getValue("a").troopCount)
        assertSame(initialActionsReference, harness.sessionController.state.value.allActionsReference)
        assertEquals(1, harness.sessionController.state.value.viewsChangedVersion)
        assertEquals("Recovered test state.", harness.controller.state.value.message?.message)
    }

    @Test
    fun `conquer troop slider previews moved troops on map`() {
        val initialState = testGameState(startingResources = 0).copy(phase = TurnPhase.Attack)
        val conqueredState = initialState.copy(
            map = initialState.map +
                ("a" to CountryState(ownerId = "0", troopCount = 2)) +
                ("b" to CountryState(ownerId = "0", troopCount = 1)),
        )
        val joinedState = JoinedGameState(
            gameId = "test",
            mapConfig = testMapConfig(),
            initialSteps = listOf(
                step(initialStartGame(initialState), initialState, 0),
                step(
                    GameAction.AttackCountry(
                        actionIndex = 1,
                        attackerCountry = "a",
                        defenderCountry = "b",
                        attackerTroops = 3,
                        attackerLosses = 0,
                        conquered = true,
                        movedTroops = 1,
                    ),
                    conqueredState,
                    0,
                ),
            ),
        )
        val gameClient = FakeGameClient(joinedState) { action, _ ->
            if (action is GameAction.AdjustAttackMove) {
                null
            } else {
                error("unsupported")
            }
        }
        val harness = GameControllerHarness(
            gameClient = gameClient,
            gameId = "test",
            playerIds = listOf("0"),
        )

        harness.mapController.clickCountry("b", isDoubleClick = false)
        harness.hudController.changeTroopSlider(2)

        val sessionState = harness.sessionController.state.value
        val displayState = sessionState.displayedView.withPendingConqueredTroopMovePreview(
            actions = sessionState.allActionsReference,
            mapState = harness.mapController.state.value,
        )
        assertEquals(1, displayState.map.getValue("a").troopCount)
        assertEquals(2, displayState.map.getValue("b").troopCount)
    }

    @Test
    fun `active session replays non local updates instead of jumping to latest`() = runTest {
        val initialState = testGameState(startingResources = 0).copy(
            phase = TurnPhase.Fortify,
            players = testGameState(startingResources = 0).players.map { player ->
                if (player.id == "1") {
                    PlayerState(id = "1", colorPaletteIndex = 1, controller = PlayerController.RandomAi)
                } else {
                    player
                }
            },
        )
        val aiTurnState = initialState.copy(
            currentPlayerId = "1",
            phase = TurnPhase.Draft,
        )
        val nextPlayerTurnState = initialState.copy(
            currentPlayerId = "0",
            phase = TurnPhase.Draft,
        )
        val gameClient = FakeGameClient(
            JoinedGameState(
                gameId = "test",
                mapConfig = testMapConfig(),
                initialSteps = listOf(step(initialStartGame(initialState), initialState, 0)),
            )
        ) { _, _ -> null }
        val viewList = gameClient.gameViewList("0")
        val sessionController = PlayerSessionControllerImpl(
            playerId = "0",
            mapConfig = testMapConfig(),
            requiresReadyHandoff = false,
            gameClient = gameClient,
            gameController = FakeGameController(),
            scope = this,
        )
        sessionController.attach()
        val replayStates = mutableListOf<ReplayState>()
        backgroundScope.launch {
            sessionController.state.collect { state ->
                replayStates += state.replayState
            }
        }
        runCurrent()

        viewList.reconcileAuthoritative(
            listOf(
                step(GameAction.EndTurn(actionIndex = 1, playerId = "0", nextPlayerId = "1"), aiTurnState, 0),
                step(GameAction.EndTurn(actionIndex = 2, playerId = "1", nextPlayerId = "0"), nextPlayerTurnState, 0),
            )
        )
        assertEquals(0, viewList.displayedActionIndex)

        sessionController.onViewListChanged(
            latestActionIndex = viewList.latestActionIndex,
            viewsChangedVersion = viewList.viewsChangedVersion,
            isReset = false,
        )
        runCurrent()

        val replayState = sessionController.state.value.replayState
        assertEquals(1, sessionController.state.value.displayedActionIndex)
        assertEquals(1, sessionController.state.value.lastViewedActionIndex)
        assertEquals(2, sessionController.state.value.latestActionIndex)
        assertTrue(replayState is ReplayState.Replaying)
        assertEquals(1, replayState.currentActionIndex)
        advanceUntilIdle()
        assertEquals(2, sessionController.state.value.displayedActionIndex)
        assertEquals(2, sessionController.state.value.lastViewedActionIndex)
        assertFalse(replayStates.any { it is ReplayState.Ready })
    }

    @Test
    fun `session can inspect history and skip back to latest`() = runTest {
        val initialState = testGameState(startingResources = 0)
        val attackState = initialState.copy(phase = TurnPhase.Attack)
        val fortifyState = initialState.copy(phase = TurnPhase.Fortify)
        val gameClient = FakeGameClient(
            JoinedGameState(
                gameId = "test",
                mapConfig = testMapConfig(),
                initialSteps = listOf(
                    step(initialStartGame(initialState), initialState, 0),
                    step(GameAction.EndDraft(actionIndex = 1), attackState, 0),
                    step(GameAction.EndAttack(actionIndex = 2), fortifyState, 0),
                ),
            )
        ) { _, _ -> null }
        val sessionController = PlayerSessionControllerImpl(
            playerId = "0",
            mapConfig = testMapConfig(),
            requiresReadyHandoff = false,
            gameClient = gameClient,
            gameController = FakeGameController(),
            scope = backgroundScope,
        )

        sessionController.attach()
        sessionController.showAction(1)

        assertEquals(1, sessionController.state.value.displayedActionIndex)
        assertEquals(2, sessionController.state.value.lastViewedActionIndex)
        assertTrue(sessionController.state.value.replayState is ReplayState.ViewingHistory)

        sessionController.skipToLatest()

        assertEquals(2, sessionController.state.value.displayedActionIndex)
        assertEquals(2, sessionController.state.value.lastViewedActionIndex)
        assertEquals(ReplayState.Idle, sessionController.state.value.replayState)
    }

    @Test
    fun `session replays from selected history point`() = runTest {
        val initialState = testGameState(startingResources = 0)
        val attackState = initialState.copy(phase = TurnPhase.Attack)
        val fortifyState = initialState.copy(phase = TurnPhase.Fortify)
        val nextDraftState = initialState.copy(
            currentPlayerId = "1",
            phase = TurnPhase.Draft,
        )
        val gameClient = FakeGameClient(
            joinedStatesByPlayerId = mapOf("0" to JoinedGameState(
                gameId = "test",
                mapConfig = testMapConfig(),
                initialSteps = listOf(
                    step(initialStartGame(initialState), initialState, 0),
                    step(GameAction.EndDraft(actionIndex = 1), attackState, 0),
                    step(GameAction.EndAttack(actionIndex = 2), fortifyState, 0),
                    step(GameAction.EndTurn(actionIndex = 3, nextPlayerId = "1"), nextDraftState, 0),
                ),
            )),
        ) { _, _ -> null }
        val sessionController = PlayerSessionControllerImpl(
            playerId = "0",
            mapConfig = testMapConfig(),
            requiresReadyHandoff = false,
            gameClient = gameClient,
            gameController = FakeGameController(),
            scope = this,
        )

        sessionController.attach()
        sessionController.setPlaybackSpeed(PlaybackSpeed.Fast)
        sessionController.showAction(1)
        sessionController.replayToLatest()

        assertTrue(sessionController.state.value.replayState is ReplayState.Replaying)
        assertEquals(1, sessionController.state.value.displayedActionIndex)

        advanceTimeBy(499.milliseconds)
        runCurrent()
        assertEquals(1, sessionController.state.value.displayedActionIndex)

        advanceTimeBy(1.milliseconds)
        runCurrent()
        assertEquals(2, sessionController.state.value.displayedActionIndex)

        advanceUntilIdle()

        assertEquals(3, sessionController.state.value.displayedActionIndex)
        assertEquals(3, sessionController.state.value.lastViewedActionIndex)
        assertEquals(ReplayState.Idle, sessionController.state.value.replayState)
    }
}

private class FakeGameController : GameController {
    override val state = kotlinx.coroutines.flow.MutableStateFlow(GameUiState())

    override fun dispose() = Unit
    override fun exit() = Unit
    override fun submitAction(action: GameAction) = Unit
    override fun dismissMessage() = Unit
}

private class GameControllerHarness(
    gameClient: GameClient,
    gameId: String,
    playerIds: List<String>,
) {
    val controller = GameControllerImpl(
        gameClient = gameClient,
        gameId = gameId,
        playerIds = playerIds,
        navController = AppNavController(),
    )
    val mapController = MapController(
        activeSession(),
        activeSession().state.value.mapConfig,
        gameClient.eventBus,
    )
    val hudController = HudController(
        activeSession(),
        mapController,
        activeSession().state.value.mapConfig,
    )

    val sessionController: PlayerSessionController
        get() = activeSession()

    fun endPhase() {
        hudController.endPhase()
        attachActiveSession()
    }

    fun attachActiveSession() {
        val activeSession = activeSession()
        mapController.attachSession(activeSession)
        hudController.attachSession(activeSession)
    }

    private fun activeSession(): PlayerSessionController =
        controller.state.value.activeSession ?: error("GameController is not ready")
}

private fun handoffGameClient(): GameClient {
    val initialState = testGameState(startingResources = 0)
    val playerZeroAttack = initialState.copy(phase = TurnPhase.Attack)
    val playerZeroFortify = initialState.copy(phase = TurnPhase.Fortify)
    val playerOneDraft = initialState.copy(
        currentPlayerId = "1",
        phase = TurnPhase.Draft,
    )
    val joinedState = JoinedGameState(
        gameId = "test",
        mapConfig = testMapConfig(),
        initialSteps = listOf(step(initialStartGame(initialState), initialState, 0)),
    )
    val playerOneJoinedState = JoinedGameState(
        gameId = "test",
        mapConfig = testMapConfig(),
        initialSteps = listOf(step(initialStartGame(initialState), initialState, 1)),
    )
    return FakeGameClient(
        mapOf(
            "0" to joinedState,
            "1" to playerOneJoinedState,
        ),
    ) { action, updateListener ->
        when (action) {
            is GameAction.EndDraft -> {
                updateListener.onUpdate("0", listOf(step(action, playerZeroAttack, 0)))
                updateListener.onUpdate("1", listOf(step(action, playerZeroAttack, 1)))
                null
            }

            is GameAction.EndAttack -> {
                updateListener.onUpdate("0", listOf(step(action, playerZeroFortify, 0)))
                updateListener.onUpdate("1", listOf(step(action, playerZeroFortify, 1)))
                null
            }

            is GameAction.EndTurn -> {
                val resolvedEndTurn = action.copy(nextPlayerId = "1")
                updateListener.onUpdate(
                    "0",
                    listOf(step(resolvedEndTurn, playerOneDraft, 0)),
                )
                updateListener.onUpdate(
                    "1",
                    listOf(
                        step(GameAction.EndDraft(actionIndex = 1), playerZeroAttack, 1),
                        step(GameAction.EndAttack(actionIndex = 2), playerZeroFortify, 1),
                        step(resolvedEndTurn, playerOneDraft, 1),
                    ),
                )
                null
            }

            else -> error("unsupported")
        }
    }
}

private class FakeGameClient(
    private val joinedStatesByPlayerId: Map<String, JoinedGameState>,
    private val submitHandler: (GameAction, TestGameEventSink) -> GameAction?,
) : GameClient {
    constructor(
        joinedState: JoinedGameState,
        submitHandler: (GameAction, TestGameEventSink) -> GameAction?,
    ) : this(
        joinedStatesByPlayerId = mapOf(joinedState.initialSteps.last().view.currentPlayerId to joinedState),
        submitHandler = submitHandler,
    )

    override val playerId: String = joinedStatesByPlayerId.keys.first()
    override val eventBus: GameEventBus = GameEventBus()
    private val notifiedTurnActionIndices = mutableSetOf<Int>()
    private val viewListsByPlayerId = joinedStatesByPlayerId.mapValues { (_, joinedState) ->
        GameViewList(joinedState.initialSteps)
    }
    private val eventSink = TestGameEventSink(eventBus, notifiedTurnActionIndices, viewListsByPlayerId)

    override suspend fun joinGame(
        gameId: String,
        playerId: String,
    ): JoinedGameState =
        joinedStatesByPlayerId.getValue(playerId).copy(
            initialSteps = viewListsByPlayerId.getValue(playerId).steps,
        )

    override fun gameViewList(playerId: String): GameViewList =
        viewListsByPlayerId.getValue(playerId)

    override fun actions(playerId: String): List<GameAction> =
        gameViewList(playerId).actions

    override fun displayedView(playerId: String): GameView =
        gameViewList(playerId).displayedView

    override fun displayedActionIndex(playerId: String): Int =
        gameViewList(playerId).displayedActionIndex

    override fun latestActionIndex(playerId: String): Int =
        gameViewList(playerId).latestActionIndex

    override fun viewChangedVersion(playerId: String): Int =
        gameViewList(playerId).viewsChangedVersion

    override fun setDisplayActionIndex(playerId: String, actionIndex: Int): Boolean =
        gameViewList(playerId).setDisplayActionIndex(actionIndex)

    override suspend fun leaveGame(gameId: String, playerIds: List<String>) = Unit

    override suspend fun submitAction(gameId: String, action: GameAction): GameAction? =
        submitHandler(action, eventSink)
}

private class TestGameEventSink(
    private val eventBus: GameEventBus,
    private val notifiedTurnActionIndices: MutableSet<Int>,
    private val viewListsByPlayerId: Map<String, GameViewList>,
) {
    fun onUpdate(
        playerId: String,
        steps: List<GameViewStep>,
    ) {
        val viewList = viewListsByPlayerId.getValue(playerId)
        viewList.reconcileAuthoritative(steps)
        eventBus.publish(
            PlayerUpdateEvent(
                playerId = playerId,
                latestActionIndex = viewList.latestActionIndex,
                viewsChangedVersion = viewList.viewsChangedVersion,
            )
        )
        steps
            .map(GameViewStep::action)
            .filterIsInstance<GameAction.EndTurn>()
            .filter { action -> notifiedTurnActionIndices.add(action.actionIndex) }
            .forEach { action ->
                eventBus.publish(TurnChangedEvent(action.nextPlayerId))
            }
    }

    fun onReset(
        playerId: String,
        steps: List<GameViewStep>,
    ) {
        val viewList = viewListsByPlayerId.getValue(playerId)
        viewList.reset(steps)
        eventBus.publish(
            PlayerUpdateEvent(
                playerId = playerId,
                latestActionIndex = viewList.latestActionIndex,
                viewsChangedVersion = viewList.viewsChangedVersion,
                isReset = true,
                message = "Recovered test state.",
            )
        )
    }
}

private fun initialStartGame(initialState: GameState) = GameAction.StartGame(
    actionIndex = 0,
    playerId = initialState.currentPlayerId,
)

private fun step(
    action: GameAction,
    gameState: GameState,
    viewerPlayerId: Int,
): GameViewStep = GameViewStep(
    action = action,
    view = GameProjector.projectView(gameState, viewerPlayerId.toString()),
)

private fun testMapConfig() = MapConfig(
    width = 100.0,
    height = 100.0,
    countries = listOf(
        MapCountryConfig(
            id = "a",
            name = "A",
            path = "",
            connectedCountries = listOf("b"),
        ),
        MapCountryConfig(
            id = "b",
            name = "B",
            path = "",
            connectedCountries = listOf("a"),
        ),
    ),
)

private fun testGameState(
    startingResources: Int = 3,
): GameState {
    val countries = linkedMapOf(
        "a" to CountryState(ownerId = "0", troopCount = 3),
        "b" to CountryState(ownerId = "1", troopCount = 1),
    )
    val players = listOf(
        PlayerState(id = "0", colorPaletteIndex = 0, controller = PlayerController.Human),
        PlayerState(id = "1", colorPaletteIndex = 1, controller = PlayerController.Human),
    )
    return GameState(
        players = players,
        map = countries,
        currentPlayerId = "0",
        roundNumber = 1,
        turnIndex = 0,
        phase = TurnPhase.Draft,
        playerResources = startingResources,
        playerResourceGain = startingResources,
        nextCardTradeBonus = 4,
    )
}

package com.lithylabs.allies

import com.lithylabs.allies.compose.screens.app.*
import com.lithylabs.allies.compose.screens.game.*
import com.lithylabs.allies.compose.screens.game.hud.*
import com.lithylabs.allies.compose.screens.game.map.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*

class GameControllerTest {

    @Test
    fun `controller shows ready after player changes`() {
        val harness = GameControllerHarness(
            clientGameService = handoffClientGameService(),
            gameId = "test",
            playerIds = listOf(0, 1),
        )

        harness.endPhase()
        harness.endPhase()
        harness.endPhase()

        val nextSessionState = harness.sessionController.state.value
        assertEquals(1, nextSessionState.playerId)
        assertEquals(0, nextSessionState.currentState.playerId)
        assertTrue(nextSessionState.replayState is ReplayState.Ready)
        assertEquals(SwitchOverlayState.Ready(playerId = 1), harness.hudController.state.value.switchOverlayState)
    }

    @Test
    fun `controller applies updates through joined service state`() {
        val initialState = testGameState(startingResources = 3)
        val draftState = initialState.copy(
            map = initialState.map + ("a" to CountryState(ownerId = 0, troopCount = 4)),
            playerResources = 2,
        )
        val joinedState = JoinedGameState(
            gameId = "test",
            mapConfig = testMapConfig(),
            initialSteps = listOf(step(initialStartGame(initialState), initialState, 0)),
        )
        val clientGameService = FakeClientGameService(
            joinedStatesByPlayerId = mapOf(
                0 to joinedState,
                1 to JoinedGameState(
                    gameId = "test",
                    mapConfig = testMapConfig(),
                    initialSteps = listOf(step(initialStartGame(initialState), initialState, 1)),
                ),
            ),
        ) { action, updateListener ->
            if (action !is GameAction.AdjustDraftTroops) {
                error("unsupported")
            }
            updateListener.update(0, listOf(step(action, draftState, 0)))
            updateListener.update(1, listOf(step(action, draftState, 1)))
            null
        }
        val harness = GameControllerHarness(
            clientGameService = clientGameService,
            gameId = "test",
            playerIds = listOf(0, 1),
        )

        harness.controller.submitAction(
            GameAction.AdjustDraftTroops(
                actionIndex = 1,
                country = "a",
                numberTroops = 1,
            )
        )

        assertEquals(4, harness.sessionController.state.value.gameView.map.getValue("a").troopCount)
        assertEquals(2, harness.sessionController.state.value.currentState.resources)
    }

    @Test
    fun `conquer clears stale attack target and selects conquered country`() {
        val initialState = testGameState(startingResources = 0).copy(phase = TurnPhase.Attack)
        val conqueredState = initialState.copy(
            map = initialState.map +
                ("a" to CountryState(ownerId = 0, troopCount = 2)) +
                ("b" to CountryState(ownerId = 0, troopCount = 1)),
        )
        val joinedState = JoinedGameState(
            gameId = "test",
            mapConfig = testMapConfig(),
            initialSteps = listOf(step(initialStartGame(initialState), initialState, 0)),
        )
        val clientGameService = FakeClientGameService(joinedState) { action, updateListener ->
            if (action !is GameAction.AttackCountry) {
                error("unsupported")
            }
            updateListener.update(
                0,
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
            clientGameService = clientGameService,
            gameId = "test",
            playerIds = listOf(0),
        )

        harness.mapController.clickCountry("a", isDoubleClick = false)
        harness.mapController.clickCountry("b", isDoubleClick = true)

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
        val clientGameService = FakeClientGameService(joinedState) { action, _ ->
            if (action !is GameAction.TargetCountry) {
                error("unsupported")
            }
            null
        }
        val harness = GameControllerHarness(
            clientGameService = clientGameService,
            gameId = "test",
            playerIds = listOf(0),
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
            randomRoll = 0.42,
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
            clientGameService = FakeClientGameService(joinedState) { _, _ -> null },
            gameId = "test",
            playerIds = listOf(0),
        )

        val combatOverlay = harness.hudController.state.value.combatOverlay as CombatOverlayState.Result
        assertEquals("A", combatOverlay.attackerCountryName)
        assertEquals("B", combatOverlay.defenderCountryName)
        assertTrue(combatOverlay.attackerWon)
        assertEquals(76.0, combatOverlay.percentWin)
        assertEquals(42.0, combatOverlay.randomRoll)
        assertEquals(1, combatOverlay.attackerLosses)
        assertEquals(1, combatOverlay.defenderLosses)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `controller reset replaces session state and clears local selection`() = runTest {
        val initialState = testGameState(startingResources = 0).copy(phase = TurnPhase.Fortify)
        val resetState = initialState.copy(
            map = initialState.map + ("a" to CountryState(ownerId = 0, troopCount = 5)),
        )
        val joinedState = JoinedGameState(
            gameId = "test",
            mapConfig = testMapConfig(),
            initialSteps = listOf(step(initialStartGame(initialState), initialState, 0)),
        )
        val clientGameService = FakeClientGameService(joinedState) { action, updateListener ->
            updateListener.reset(0, listOf(step(action, resetState, 0)))
            action
        }
        val harness = GameControllerHarness(
            clientGameService = clientGameService,
            gameId = "test",
            playerIds = listOf(0),
        )
        backgroundScope.launch {
            harness.controller.events.collect(harness::handleEvent)
        }
        runCurrent()

        harness.mapController.clickCountry("a", isDoubleClick = false)
        assertEquals("a", harness.mapController.state.value.selectedCountry)

        harness.controller.submitAction(GameAction.EndAttack(actionIndex = 1))
        runCurrent()

        assertNull(harness.mapController.state.value.selectedCountry)
        assertEquals(5, harness.sessionController.state.value.gameView.map.getValue("a").troopCount)
        assertNotNull(harness.hudController.state.value.notificationMessage)
    }

    @Test
    fun `conquer troop slider previews moved troops on map`() {
        val initialState = testGameState(startingResources = 0).copy(phase = TurnPhase.Attack)
        val conqueredState = initialState.copy(
            map = initialState.map +
                ("a" to CountryState(ownerId = 0, troopCount = 2)) +
                ("b" to CountryState(ownerId = 0, troopCount = 1)),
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
        val clientGameService = FakeClientGameService(joinedState) { action, _ ->
            if (action is GameAction.AdjustAttackMove) {
                null
            } else {
                error("unsupported")
            }
        }
        val harness = GameControllerHarness(
            clientGameService = clientGameService,
            gameId = "test",
            playerIds = listOf(0),
        )

        harness.mapController.clickCountry("b", isDoubleClick = false)
        harness.hudController.changeTroopSlider(2)

        val sessionState = harness.sessionController.state.value
        val displayState = sessionState.currentState.withPendingConqueredTroopMovePreview(
            actions = sessionState.allActionSteps.map(GameViewStep::action),
            mapState = harness.mapController.state.value,
        )
        assertEquals(1, displayState.map.getValue("a").troopCount)
        assertEquals(2, displayState.map.getValue("b").troopCount)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `active session replays non local updates instead of jumping to latest`() = runTest {
        val initialState = testGameState(startingResources = 0).copy(
            phase = TurnPhase.Fortify,
            players = testGameState(startingResources = 0).players.map { player ->
                if (player.id == 1) {
                    PlayerState(id = 1, colorPaletteIndex = 1, controller = PlayerController.RandomAi)
                } else {
                    player
                }
            },
        )
        val aiTurnState = initialState.copy(
            currentPlayerId = 1,
            phase = TurnPhase.Draft,
        )
        val nextPlayerTurnState = initialState.copy(
            currentPlayerId = 0,
            phase = TurnPhase.Draft,
        )
        val sessionController = PlayerSessionControllerImpl(
            playerId = 0,
            mapConfig = testMapConfig(),
            initialSteps = listOf(step(initialStartGame(initialState), initialState, 0)),
            requiresReadyHandoff = false,
            gameController = FakeGameController(),
            scope = this,
        )
        sessionController.attach()
        val replayStates = mutableListOf<ReplayState>()
        val unsubscribe = sessionController.addStateListener { state ->
            replayStates += state.replayState
        }

        sessionController.update(
            playerId = 0,
            steps = listOf(
                step(GameAction.EndTurn(actionIndex = 1, playerId = 0, nextPlayerId = 1), aiTurnState, 0),
                step(GameAction.EndTurn(actionIndex = 2, playerId = 1, nextPlayerId = 0), nextPlayerTurnState, 0),
            ),
        )
        runCurrent()

        val replayState = sessionController.state.value.replayState
        assertEquals(1, sessionController.displayedActionIndex)
        assertEquals(1, sessionController.lastViewedActionIndex)
        assertEquals(2, sessionController.latestActionIndex)
        assertTrue(replayState is ReplayState.Replaying)
        assertEquals(1, replayState.currentActionIndex)
        advanceUntilIdle()
        assertEquals(2, sessionController.displayedActionIndex)
        assertEquals(2, sessionController.lastViewedActionIndex)
        assertFalse(replayStates.any { it is ReplayState.Ready })
        unsubscribe()
    }
}

private class FakeGameController : GameController {
    override val joinErrorState = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    override val sessionControllerState = kotlinx.coroutines.flow.MutableStateFlow<PlayerSessionController?>(null)
    override val events = kotlinx.coroutines.flow.MutableSharedFlow<GameControllerEvent>()
    override val sessionController: PlayerSessionController
        get() = error("Not used")

    override fun dispose() = Unit
    override fun exit() = Unit
    override fun submitAction(action: GameAction) = Unit
}

private class GameControllerHarness(
    clientGameService: ClientGameService,
    gameId: String,
    playerIds: List<Int>,
) {
    val controller = GameControllerImpl(
        clientGameService = clientGameService,
        gameId = gameId,
        playerIds = playerIds,
        navController = AppNavController(),
    )
    val mapController = MapController(controller.sessionController, controller.sessionController.state.value.mapConfig)
    val hudController = HudController(controller.sessionController, mapController, controller.sessionController.state.value.mapConfig)

    val sessionController: PlayerSessionController
        get() = controller.sessionController

    fun endPhase() {
        hudController.endPhase()
        attachActiveSession()
    }

    fun attachActiveSession() {
        val activeSession = controller.sessionController
        mapController.attachSession(activeSession)
        hudController.attachSession(activeSession)
    }

    fun handleEvent(event: GameControllerEvent) {
        when (event) {
            is GameControllerEvent.StateReset -> {
                if (event.resetActiveSession) {
                    mapController.reset()
                }
                hudController.showStateResetNotification()
            }
        }
    }
}

private fun handoffClientGameService(): ClientGameService {
    val initialState = testGameState(startingResources = 0)
    val playerZeroAttack = initialState.copy(phase = TurnPhase.Attack)
    val playerZeroFortify = initialState.copy(phase = TurnPhase.Fortify)
    val playerOneDraft = initialState.copy(
        currentPlayerId = 1,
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
    return FakeClientGameService(
        mapOf(
            0 to joinedState,
            1 to playerOneJoinedState,
        ),
    ) { action, updateListener ->
        when (action) {
            is GameAction.EndDraft -> {
                updateListener.update(0, listOf(step(action, playerZeroAttack, 0)))
                updateListener.update(1, listOf(step(action, playerZeroAttack, 1)))
                null
            }

            is GameAction.EndAttack -> {
                updateListener.update(0, listOf(step(action, playerZeroFortify, 0)))
                updateListener.update(1, listOf(step(action, playerZeroFortify, 1)))
                null
            }

            is GameAction.EndTurn -> {
                val resolvedEndTurn = action.copy(nextPlayerId = 1)
                updateListener.update(
                    0,
                    listOf(step(resolvedEndTurn, playerOneDraft, 0)),
                )
                updateListener.update(
                    1,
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

private class FakeClientGameService(
    private val joinedStatesByPlayerId: Map<Int, JoinedGameState>,
    private val submitHandler: (GameAction, PlayerUpdateListener) -> GameAction?,
) : ClientGameService {
    constructor(
        joinedState: JoinedGameState,
        submitHandler: (GameAction, PlayerUpdateListener) -> GameAction?,
    ) : this(
        joinedStatesByPlayerId = mapOf(joinedState.initialSteps.last().view.currentPlayerId to joinedState),
        submitHandler = submitHandler,
    )

    override val playerId: Int = joinedStatesByPlayerId.keys.first()
    private val playerTurnListeners = linkedSetOf<PlayerTurnListener>()
    private val notifiedTurnActionIndices = mutableSetOf<Int>()
    private var updateListener: PlayerUpdateListener? = null

    override fun addPlayerTurnListener(listener: PlayerTurnListener): EventSubscription {
        playerTurnListeners += listener
        return EventSubscription { playerTurnListeners -= listener }
    }

    override suspend fun joinGame(
        gameId: String,
        playerId: Int,
        updateListener: PlayerUpdateListener,
    ): JoinedGameState {
        this.updateListener = object : PlayerUpdateListener {
            override fun update(
                playerId: Int,
                steps: List<GameViewStep>,
            ) {
                updateListener.update(playerId, steps)
                steps
                    .map(GameViewStep::action)
                    .filterIsInstance<GameAction.EndTurn>()
                    .filter { action -> notifiedTurnActionIndices.add(action.actionIndex) }
                    .forEach { action ->
                        playerTurnListeners.forEach { listener ->
                            listener.onTurnChanged(action.nextPlayerId)
                        }
                    }
            }

            override fun reset(
                playerId: Int,
                steps: List<GameViewStep>,
            ) {
                updateListener.reset(playerId, steps)
            }
        }
        return joinedStatesByPlayerId.getValue(playerId)
    }

    override suspend fun leaveGame(gameId: String, playerIds: List<Int>) = Unit

    override suspend fun submitAction(gameId: String, action: GameAction): GameAction? =
        submitHandler(action, updateListener ?: error("Missing update listener"))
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
    view = GameMgr.convertToView(gameState, viewerPlayerId),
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
        "a" to CountryState(ownerId = 0, troopCount = 3),
        "b" to CountryState(ownerId = 1, troopCount = 1),
    )
    val players = listOf(
        PlayerState(id = 0, colorPaletteIndex = 0, controller = PlayerController.Human),
        PlayerState(id = 1, colorPaletteIndex = 1, controller = PlayerController.Human),
    )
    return GameState(
        players = players,
        map = countries,
        currentPlayerId = 0,
        roundNumber = 1,
        turnIndex = 0,
        phase = TurnPhase.Draft,
        playerResources = startingResources,
        playerResourceGain = startingResources,
        nextCardTradeBonus = 4,
    )
}

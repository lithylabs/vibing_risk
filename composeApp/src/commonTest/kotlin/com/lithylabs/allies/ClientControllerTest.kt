package com.lithylabs.allies

import com.lithylabs.allies.local.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.test.*

class ClientControllerTest {

    @Test
    fun `client shows ready after local player changes`() {
        val game = handoffGame(requiresReadyHandoff = true)
        val controller = ClientController(
            game = game,
            scope = CoroutineScope(SupervisorJob()),
            mapConfig = testMapConfig(),
        )

        assertEquals(ClientMode.Playing, controller.state.value.mode)

        controller.submitAction(GameAction.EndDraft(actionIndex = 1))
        controller.submitAction(GameAction.EndAttack(actionIndex = 2))
        controller.submitAction(GameAction.EndTurn(actionIndex = 3))

        assertEquals(1, controller.playerId)
        assertEquals(0, controller.state.value.currentState.playerId)
        assertTrue(
            controller.state.value.replayState is ReplayState.Ready,
            "Expected ready state, was ${controller.state.value.replayState}",
        )
    }

    @Test
    fun `game host applies actions without the screen mutating game state directly`() {
        val game = LocalGame(
            playerIds = listOf(0, 1),
            playerControllers = mapOf(
                0 to PlayerController.Human,
                1 to PlayerController.Human,
            ),
            mapConfig = testMapConfig(),
        )
        val activePlayerId = game.activeSession.value.playerId
        val ownedCountry = game.activeSession.value.gameView.value.map.entries.first { (_, country) ->
            country.ownerId == activePlayerId
        }.key
        val initialTroops = game.activeSession.value.gameView.value.map.getValue(ownedCountry).troopCount
        val initialStepCount = game.activeSession.value.steps.value.size

        val result = game.submitAction(
            GameAction.AdjustDraftTroops(
                actionIndex = 1,
                country = ownedCountry,
                numberTroops = 1,
            )
        )

        assertTrue(result is GameActionResult.Accepted)
        assertEquals(
            initialStepCount + 1,
            game.activeSession.value.steps.value.size,
        )
        assertEquals(
            initialTroops + 1,
            game.activeSession.value.gameView.value.map.getValue(ownedCountry).troopCount,
        )
    }

    @Test
    fun `game host processes ai turns immediately after human action`() {
        val game = aiTurnGame()
        val controller = ClientController(
            game = game,
            scope = CoroutineScope(SupervisorJob()),
            mapConfig = isolatedMapConfig(),
        )

        controller.submitAction(GameAction.EndDraft(actionIndex = 1))
        controller.submitAction(GameAction.EndAttack(actionIndex = 2))
        controller.submitAction(GameAction.EndTurn(actionIndex = 3))

        assertEquals(0, controller.playerId)
        assertEquals(0, controller.state.value.currentState.playerId)
        assertEquals(TurnPhase.Fortify, controller.state.value.currentState.phase)
        assertFalse(controller.state.value.replayState is ReplayState.Ready)
    }

    @Test
    fun `controller shows ready state from previous player cursor after session switch`() {
        val game = handoffGame(requiresReadyHandoff = true)
        game.sessionFor(1)
        val controller = ClientController(
            game = game,
            scope = CoroutineScope(SupervisorJob()),
            mapConfig = testMapConfig(),
        )

        controller.submitAction(GameAction.EndDraft(actionIndex = 1))
        controller.submitAction(GameAction.EndAttack(actionIndex = 2))
        controller.submitAction(GameAction.EndTurn(actionIndex = 3))

        assertTrue(
            controller.state.value.replayState is ReplayState.Ready,
            "Expected ready state, was ${controller.state.value.replayState}",
        )
        assertEquals(0, controller.state.value.currentState.playerId)
    }
}

private fun handoffGame(
    requiresReadyHandoff: Boolean,
): FakeGame {
    val initialState = testGameState(startingResources = 0)
    val playerZeroAttack = initialState.copy(phase = TurnPhase.Attack)
    val playerZeroFortify = initialState.copy(phase = TurnPhase.Fortify)
    val playerOneDraft = initialState.copy(
        currentPlayerId = 1,
        phase = TurnPhase.Draft,
    )

    lateinit var game: FakeGame
    val sessions = buildSessions(initialState, listOf(0, 1)) { action ->
        game.handleAction(action)
    }
    game = FakeGame(
        sessions = sessions,
        initialActivePlayerId = 0,
        requiresReadyHandoff = requiresReadyHandoff,
    ) { action ->
        when (action) {
            is GameAction.EndDraft -> {
                pushSteps(
                    playerId = 0,
                    steps = listOf(step(action, playerZeroAttack, 0)),
                    showLatest = true,
                    markSeen = true,
                )
                GameActionResult.Accepted(action)
            }

            is GameAction.EndAttack -> {
                pushSteps(
                    playerId = 0,
                    steps = listOf(step(action, playerZeroFortify, 0)),
                    showLatest = true,
                    markSeen = true,
                )
                GameActionResult.Accepted(action)
            }

            is GameAction.EndTurn -> {
                val startTurn = GameAction.StartTurn(
                    actionIndex = 4,
                    playerId = 1,
                    roundNumber = 1,
                    resources = 0,
                )
                pushSteps(
                    playerId = 0,
                    steps = listOf(
                        step(action, playerOneDraft, 0),
                        step(startTurn, playerOneDraft, 0),
                    ),
                    showLatest = true,
                    markSeen = true,
                )
                pushSteps(
                    playerId = 1,
                    steps = listOf(
                        step(GameAction.EndDraft(actionIndex = 1), playerZeroAttack, 1),
                        step(GameAction.EndAttack(actionIndex = 2), playerZeroFortify, 1),
                        step(action, playerOneDraft, 1),
                        step(startTurn, playerOneDraft, 1),
                    ),
                )
                switchSession(
                    playerId = 1,
                    handoffState = HandoffState(
                        playerId = 1,
                        fromActionIndex = 1,
                        toActionIndex = 4,
                    ),
                )
                GameActionResult.Accepted(action)
            }

            else -> GameActionResult.Rejected("Unsupported action: $action")
        }
    }
    return game
}

private fun aiTurnGame(): FakeGame {
    val initialState = testGameState(
        startingResources = 0,
        playerControllers = mapOf(1 to PlayerController.RandomAi),
    )
    val playerZeroAttack = initialState.copy(phase = TurnPhase.Attack)
    val playerZeroFortify = initialState.copy(phase = TurnPhase.Fortify)
    val playerOneDraft = initialState.copy(
        currentPlayerId = 1,
        phase = TurnPhase.Draft,
    )
    val playerOneAttack = playerOneDraft.copy(phase = TurnPhase.Attack)
    val playerOneFortify = playerOneDraft.copy(phase = TurnPhase.Fortify)
    val playerZeroRoundTwoDraft = initialState.copy(
        turnIndex = 1,
        roundNumber = 2,
        phase = TurnPhase.Draft,
    )
    val playerZeroRoundTwoAttack = playerZeroRoundTwoDraft.copy(phase = TurnPhase.Attack)
    val playerZeroRoundTwoFortify = playerZeroRoundTwoAttack.copy(phase = TurnPhase.Fortify)

    lateinit var game: FakeGame
    val sessions = buildSessions(initialState, listOf(0, 1)) { action ->
        game.handleAction(action)
    }
    game = FakeGame(
        sessions = sessions,
        initialActivePlayerId = 0,
        requiresReadyHandoff = false,
    ) { action ->
        when (action) {
            is GameAction.EndDraft -> {
                pushSteps(
                    playerId = 0,
                    steps = listOf(step(action, playerZeroAttack, 0)),
                    showLatest = true,
                    markSeen = true,
                )
                GameActionResult.Accepted(action)
            }

            is GameAction.EndAttack -> {
                pushSteps(
                    playerId = 0,
                    steps = listOf(step(action, playerZeroFortify, 0)),
                    showLatest = true,
                    markSeen = true,
                )
                GameActionResult.Accepted(action)
            }

            is GameAction.EndTurn -> {
                pushSteps(
                    playerId = 0,
                    steps = listOf(
                        step(action, playerOneDraft, 0),
                        step(
                            GameAction.StartTurn(
                                actionIndex = 4,
                                playerId = 1,
                                roundNumber = 1,
                                resources = 0,
                            ),
                            playerOneDraft,
                            0,
                        ),
                        step(GameAction.EndDraft(actionIndex = 5), playerOneAttack, 0),
                        step(GameAction.EndAttack(actionIndex = 6), playerOneFortify, 0),
                        step(GameAction.EndTurn(actionIndex = 7), playerZeroRoundTwoDraft, 0),
                        step(
                            GameAction.StartTurn(
                                actionIndex = 8,
                                playerId = 0,
                                roundNumber = 2,
                                resources = 0,
                            ),
                            playerZeroRoundTwoDraft,
                            0,
                        ),
                        step(GameAction.EndDraft(actionIndex = 9), playerZeroRoundTwoAttack, 0),
                        step(GameAction.EndAttack(actionIndex = 10), playerZeroRoundTwoFortify, 0),
                    ),
                    showLatest = true,
                    markSeen = true,
                )
                GameActionResult.Accepted(action)
            }

            else -> GameActionResult.Rejected("Unsupported action: $action")
        }
    }
    return game
}

private fun buildSessions(
    initialGameState: GameState,
    playerIds: List<Int>,
    submitAction: (GameAction) -> GameActionResult,
): Map<Int, GameSession> {
    val initialAction = GameAction.StartTurn(
        actionIndex = 0,
        playerId = initialGameState.currentPlayerId,
        roundNumber = initialGameState.roundNumber,
        resources = initialGameState.resources,
    )
    return playerIds.associateWith { playerId ->
        GameSession(
            playerId = playerId,
            submitActionToGame = submitAction,
            initialView = GameMgr.convertToView(initialGameState, playerId),
            initialSteps = listOf(step(initialAction, initialGameState, playerId)),
        )
    }
}

private fun step(
    action: GameAction,
    gameState: GameState,
    viewerPlayerId: Int,
): GameViewStep = GameViewStep(
    action = action,
    view = GameMgr.convertToView(gameState, viewerPlayerId),
)

private class FakeGame(
    private val sessions: Map<Int, GameSession>,
    initialActivePlayerId: Int,
    override val requiresReadyHandoff: Boolean,
    private val actionHandler: FakeGame.(GameAction) -> GameActionResult,
) : Game {
    override val gameId: String = "test"
    private val _activeSession = MutableStateFlow(sessions.getValue(initialActivePlayerId))
    private val _handoffState = MutableStateFlow<HandoffState?>(null)

    override val activeSession: StateFlow<GameSession> = _activeSession.asStateFlow()
    override val handoffState: StateFlow<HandoffState?> = _handoffState.asStateFlow()

    override fun sessionFor(playerId: Int): GameSession = sessions.getValue(playerId)

    override fun submitAction(action: GameAction): GameActionResult =
        activeSession.value.submitAction(action)

    override fun clearHandoff() {
        _handoffState.value = null
    }

    fun handleAction(action: GameAction): GameActionResult =
        actionHandler(action)

    fun pushSteps(
        playerId: Int,
        steps: List<GameViewStep>,
        showLatest: Boolean = false,
        markSeen: Boolean = false,
    ) {
        val session = sessions.getValue(playerId)
        session.receive(
            GameUpdateMessage(
                update = PlayerGameUpdate(
                    playerId = playerId,
                    steps = steps,
                )
            )
        )
        if (showLatest) {
            session.showLatest(markSeen)
        }
    }

    fun switchSession(
        playerId: Int,
        handoffState: HandoffState? = null,
    ) {
        _handoffState.value = handoffState
        _activeSession.value = sessions.getValue(playerId)
    }
}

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

private fun isolatedMapConfig() = MapConfig(
    width = 100.0,
    height = 100.0,
    countries = listOf(
        MapCountryConfig(
            id = "a",
            name = "A",
            path = "",
            connectedCountries = emptyList(),
        ),
        MapCountryConfig(
            id = "b",
            name = "B",
            path = "",
            connectedCountries = emptyList(),
        ),
    ),
)

private fun testGameState(
    startingResources: Int = 3,
    playerControllers: Map<Int, PlayerController> = emptyMap(),
): GameState {
    val countries = linkedMapOf(
        "a" to CountryState(ownerId = 0, troopCount = 3),
        "b" to CountryState(ownerId = 1, troopCount = 1),
    )
    return GameState(
        players = mapOf(
            0 to PlayerState(
                id = 0,
                colorPaletteIndex = 0,
                controller = playerControllers[0] ?: PlayerController.Human,
            ),
            1 to PlayerState(
                id = 1,
                colorPaletteIndex = 1,
                controller = playerControllers[1] ?: PlayerController.Human,
            ),
        ),
        playerOrder = listOf(0, 1),
        map = countries,
        turnIndex = 0,
        roundNumber = 1,
        currentPlayerId = 0,
        phase = TurnPhase.Draft,
        resources = startingResources,
        resourceGain = 3,
    )
}

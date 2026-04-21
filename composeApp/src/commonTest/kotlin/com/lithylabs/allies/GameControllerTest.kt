package com.lithylabs.allies

import com.lithylabs.allies.local.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlin.test.*

class GameControllerTest {

    @Test
    fun `controller shows ready after local player changes`() {
        val controller = GameController(handoffGame())

        assertEquals(ClientMode.Playing, controller.activeSessionController.value.state.value.mode)

        val activeSession = controller.activeSessionController.value
        activeSession.endPhase()
        activeSession.endPhase()
        activeSession.endPhase()

        val nextSession = controller.activeSessionController.value
        assertEquals(1, nextSession.playerId)
        assertEquals(0, nextSession.state.value.currentState.playerId)
        assertTrue(
            nextSession.state.value.replayState is ReplayState.Ready,
            "Expected ready state, was ${nextSession.state.value.replayState}",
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
            scope = CoroutineScope(SupervisorJob()),
        )
        val activeSession = game.activeSessionController()
        val activePlayerId = activeSession.playerId
        val ownedCountry = activeSession.state.value.gameView.map.entries.first { (_, country) ->
            country.ownerId == activePlayerId
        }.key
        val initialTroops = activeSession.state.value.gameView.map.getValue(ownedCountry).troopCount
        val initialStepCount = activeSession.state.value.steps.size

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
            activeSession.state.value.steps.size,
        )
        assertEquals(
            initialTroops + 1,
            activeSession.state.value.gameView.map.getValue(ownedCountry).troopCount,
        )
    }

    @Test
    fun `game host processes ai turns immediately after human action`() {
        val controller = GameController(aiTurnGame())

        val activeSession = controller.activeSessionController.value
        activeSession.endPhase()
        activeSession.endPhase()
        activeSession.endPhase()

        val resultingSession = controller.activeSessionController.value
        assertEquals(0, resultingSession.playerId)
        assertEquals(0, resultingSession.state.value.currentState.playerId)
        assertEquals(TurnPhase.Fortify, resultingSession.state.value.currentState.phase)
        assertFalse(resultingSession.state.value.replayState is ReplayState.Ready)
    }

    @Test
    fun `controller shows ready state from previous player cursor after session switch`() {
        val game = handoffGame()
        game.sessionFor(1)
        val controller = GameController(game)

        val activeSession = controller.activeSessionController.value
        activeSession.endPhase()
        activeSession.endPhase()
        activeSession.endPhase()

        val nextSession = controller.activeSessionController.value
        assertTrue(
            nextSession.state.value.replayState is ReplayState.Ready,
            "Expected ready state, was ${nextSession.state.value.replayState}",
        )
        assertEquals(0, nextSession.state.value.currentState.playerId)
    }
}

private fun handoffGame(): FakeGame {
    val initialState = testGameState(startingResources = 0)
    val playerZeroAttack = initialState.copy(phase = TurnPhase.Attack)
    val playerZeroFortify = initialState.copy(phase = TurnPhase.Fortify)
    val playerOneDraft = initialState.copy(
        currentPlayerId = 1,
        phase = TurnPhase.Draft,
    )

    lateinit var game: FakeGame
    val sessions = buildSessions(initialState, listOf(0, 1))
    game = FakeGame(
        sessions = sessions,
        initialActivePlayerId = 0,
        requiresReadyHandoff = true,
    ) { action ->
        when (action) {
            is GameAction.EndDraft -> {
                pushSteps(
                    playerId = 0,
                    steps = listOf(step(action, playerZeroAttack, 0)),
                    showLatest = true,
                    markViewed = true,
                )
                GameActionResult.Accepted(action)
            }

            is GameAction.EndAttack -> {
                pushSteps(
                    playerId = 0,
                    steps = listOf(step(action, playerZeroFortify, 0)),
                    showLatest = true,
                    markViewed = true,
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
                    markViewed = true,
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
                    handoff = HandoffState(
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
    val sessions = buildSessions(initialState, listOf(0, 1))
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
                    markViewed = true,
                )
                GameActionResult.Accepted(action)
            }

            is GameAction.EndAttack -> {
                pushSteps(
                    playerId = 0,
                    steps = listOf(step(action, playerZeroFortify, 0)),
                    showLatest = true,
                    markViewed = true,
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
                    markViewed = true,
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
): Map<Int, PlayerSessionController> {
    val initialAction = GameAction.StartTurn(
        actionIndex = 0,
        playerId = initialGameState.currentPlayerId,
        roundNumber = initialGameState.roundNumber,
        resources = initialGameState.resources,
    )
    return playerIds.associateWith { playerId ->
        PlayerSessionController(
            playerId = playerId,
            initialView = GameMgr.convertToView(initialGameState, playerId),
            initialSteps = listOf(step(initialAction, initialGameState, playerId)),
            scope = CoroutineScope(SupervisorJob()),
            mapConfig = testMapConfig(),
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
    private val sessions: Map<Int, PlayerSessionController>,
    initialActivePlayerId: Int,
    override val requiresReadyHandoff: Boolean,
    private val actionHandler: FakeGame.(GameAction) -> GameActionResult,
) : Game, PlayerSessionController.Coordinator {
    override val gameId: String = "test"
    private var activeSession = sessions.getValue(initialActivePlayerId)
    private var activeSessionListener: (PlayerSessionController) -> Unit = {}
    private var handoffListener: (HandoffState?) -> Unit = {}

    init {
        sessions.values.forEach { it.bindCoordinator(this) }
    }

    override fun activeSessionController(): PlayerSessionController = activeSession

    override fun sessionFor(playerId: Int): PlayerSessionController = sessions.getValue(playerId)

    override fun submitAction(action: GameAction): GameActionResult =
        actionHandler(action)

    override fun clearHandoff() {
        handoffListener(null)
    }

    override fun setActiveSessionListener(listener: (PlayerSessionController) -> Unit) {
        activeSessionListener = listener
    }

    override fun setHandoffListener(listener: (HandoffState?) -> Unit) {
        handoffListener = listener
    }

    fun pushSteps(
        playerId: Int,
        steps: List<GameViewStep>,
        showLatest: Boolean = false,
        markViewed: Boolean = false,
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
            session.showLatest(markViewed)
        }
    }

    fun switchSession(
        playerId: Int,
        handoff: HandoffState? = null,
    ) {
        handoffListener(handoff)
        activeSession = sessions.getValue(playerId)
        activeSessionListener(activeSession)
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

private fun testGameState(
    startingResources: Int = 3,
    playerControllers: Map<Int, PlayerController> = emptyMap(),
): GameState {
    val countries = linkedMapOf(
        "a" to CountryState(ownerId = 0, troopCount = 3),
        "b" to CountryState(ownerId = 1, troopCount = 1),
    )
    val players = mapOf(
        0 to PlayerState(id = 0, colorPaletteIndex = 0, controller = playerControllers[0] ?: PlayerController.Human),
        1 to PlayerState(id = 1, colorPaletteIndex = 1, controller = playerControllers[1] ?: PlayerController.Human),
    )
    return GameState(
        players = players,
        map = countries,
        playerOrder = listOf(0, 1),
        currentPlayerId = 0,
        roundNumber = 1,
        turnIndex = 0,
        phase = TurnPhase.Draft,
        resources = startingResources,
        resourceGain = startingResources,
        nextCardTradeBonus = 4,
    )
}

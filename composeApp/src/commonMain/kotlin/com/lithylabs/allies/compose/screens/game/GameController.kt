package com.lithylabs.allies.compose.screens.game

import androidx.lifecycle.*
import com.lithylabs.allies.*
import com.lithylabs.allies.compose.screens.app.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/**
 * Coordinates game-level session lifecycle for the game screen.
 *
 * The controller joins all requested player sessions, exposes the currently
 * active player session, forwards submitted actions to the game service, and
 * handles leaving the game. Session-owned concerns such as ready handoff,
 * replay, playback speed, map state, and HUD state remain on the session or
 * their dedicated UI controllers.
 */
interface GameController {
    /**
     * Error message from the initial join flow, or null while joining succeeds.
     */
    val joinErrorState: StateFlow<String?>

    /**
     * Session currently attached to the screen, or null until the game is ready.
     */
    val activeSessionState: StateFlow<PlayerSessionController?>

    /**
     * One-off game-level events that the route must apply to shared UI
     * controllers.
     */
    val events: SharedFlow<GameControllerEvent>

    /**
     * Leaves the game, detaches subscriptions, and disposes all player sessions.
     */
    fun dispose()

    /**
     * Disposes the controller and navigates back to the home screen.
     */
    fun exit()

    /**
     * Submits a player action to the backing game service.
     */
    fun submitAction(action: GameAction)
}

/**
 * One-off events emitted by [GameController] for route-level coordination.
 */
sealed interface GameControllerEvent {
    /**
     * Indicates that the service reset a player's state.
     *
     * When [resetActiveSession] is true, the route should also reset shared UI
     * controllers that are currently attached to that session.
     */
    data class StateReset(
        val resetActiveSession: Boolean,
    ) : GameControllerEvent
}

/**
 * Default [GameController] implementation backed by [ClientGameService].
 *
 * This class listens for player updates and turn changes, creates one
 * [PlayerSessionController] per joined player, and attaches the session whose
 * player is currently active.
 */
class GameControllerImpl(
    private val clientGameService: ClientGameService,
    private val gameId: String,
    private val playerIds: List<Int>,
    private val navController: AppNavController,
) : ViewModel(), GameController, PlayerUpdateListener, PlayerTurnListener {
    private val _joinError = MutableStateFlow<String?>(null)
    override val joinErrorState: StateFlow<String?> = _joinError.asStateFlow()
    private val _events = MutableSharedFlow<GameControllerEvent>(extraBufferCapacity = 16)
    override val events: SharedFlow<GameControllerEvent> = _events.asSharedFlow()
    private var isDisposed = false
    private var joinJob: Job? = null
    private var turnSubscription: EventSubscription? = null

    private val sessionsByPlayerId = mutableMapOf<Int, PlayerSessionController>()
    private val _activeSession = MutableStateFlow<PlayerSessionController?>(null)
    override val activeSessionState: StateFlow<PlayerSessionController?> = _activeSession.asStateFlow()

    init {
        turnSubscription = clientGameService.addPlayerTurnListener(this)
        joinJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            runCatching {
                playerIds.associateWith { playerId ->
                    clientGameService.joinGame(gameId, playerId, this@GameControllerImpl)
                }
            }.onSuccess(::initializeGame).onFailure { error ->
                _joinError.value = error.message ?: "Failed to join game"
            }
        }
    }

    override fun onUpdate(
        playerId: Int,
        steps: List<GameViewStep>,
    ) {
        val sessionController = sessionsByPlayerId[playerId] ?: return
        steps
            .sortedBy { it.action.actionIndex }
            .forEach { step ->
                sessionController.onUpdate(playerId, listOf(step))
            }
    }

    override fun onReset(
        playerId: Int,
        steps: List<GameViewStep>,
    ) {
        val sessionController = sessionsByPlayerId[playerId] ?: return
        sessionController.onReset(
            playerId = playerId,
            steps = steps.sortedBy { step -> step.action.actionIndex },
        )
        _events.tryEmit(
            GameControllerEvent.StateReset(
                resetActiveSession = _activeSession.value === sessionController,
            )
        )
    }

    private fun initializeGame(joinedStatesByPlayerId: Map<Int, JoinedGameState>) {
        if (joinedStatesByPlayerId.isEmpty()) {
            error("No players joined game $gameId")
        }
        val requiresReadyHandoff = joinedStatesByPlayerId.size > 1
        sessionsByPlayerId.clear()
        sessionsByPlayerId.putAll(joinedStatesByPlayerId.mapValues { (playerId, joinedState) ->
            val steps = joinedState.initialSteps
            PlayerSessionControllerImpl(
                playerId = playerId,
                mapConfig = joinedState.mapConfig,
                initialSteps = steps,
                requiresReadyHandoff = requiresReadyHandoff,
                gameController = this,
                scope = viewModelScope,
            )
        })
        val activePlayerId = joinedStatesByPlayerId.values
            .firstNotNullOfOrNull { joinedState -> joinedState.initialSteps.lastOrNull()?.view?.currentPlayerId }
            ?: playerIds.first()
        val activeSession = sessionsByPlayerId[activePlayerId]
            ?: sessionsByPlayerId.getValue(playerIds.first())
        _activeSession.value = activeSession
        activeSession.attach()
    }

    override fun dispose() {
        if (isDisposed) {
            return
        }
        isDisposed = true
        joinJob?.cancel()
        if (sessionsByPlayerId.isNotEmpty()) {
            viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
                clientGameService.leaveGame(gameId, playerIds)
            }
        }
        turnSubscription?.unsubscribe()
        turnSubscription = null
        sessionsByPlayerId.values.forEach(PlayerSessionController::dispose)
    }

    override fun exit() {
        dispose()
        navController.navHome()
    }

    override fun onCleared() {
        dispose()
    }

    override fun submitAction(action: GameAction) {
        check(sessionsByPlayerId.isNotEmpty()) { "Game is not ready" }
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            clientGameService.submitAction(gameId, action)
        }
    }

    override fun onTurnChanged(playerId: Int) {
        val nextSession = sessionsByPlayerId[playerId] ?: return
        val activeSession = _activeSession.value

        if (activeSession !== nextSession) {
            activeSession?.detach()
            _activeSession.value = nextSession
        }
        nextSession.attach()
    }
}

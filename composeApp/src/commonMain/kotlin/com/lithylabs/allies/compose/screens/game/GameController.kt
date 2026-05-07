package com.lithylabs.allies.compose.screens.game

import androidx.lifecycle.*
import com.lithylabs.allies.*
import com.lithylabs.allies.compose.screens.app.*
import com.lithylabs.allies.local.eventbus.*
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
     * Game-level UI state, including the active session and any message that should be shown.
     */
    val state: StateFlow<GameUiState>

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

    fun dismissMessage()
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
    private val playerIds: List<String>,
    private val navController: AppNavController,
) : ViewModel(), GameController, PlayerUpdateEventListener, RecoveryEventListener, TurnChangedEventListener {
    private val _state = MutableStateFlow(GameUiState())
    override val state: StateFlow<GameUiState> = _state.asStateFlow()
    private var isDisposed = false
    private var joinJob: Job? = null
    private var eventBusJob: Job? = null

    private val sessionsByPlayerId = mutableMapOf<String, PlayerSessionController>()

    init {
        eventBusJob = viewModelScope.launch(context = Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
            clientGameService.eventBus.subscribe(this@GameControllerImpl)
        }
        joinJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            runCatching {
                playerIds.associateWith { playerId ->
                    clientGameService.joinGame(gameId, playerId)
                }
            }.onSuccess(::initializeGame).onFailure { error ->
                _state.update {
                    it.copy(
                        message = GameUiMessage(
                            title = "Failed to join game",
                            message = error.message ?: "Failed to join game",
                        ),
                    )
                }
            }
        }
    }

    override fun onPlayerUpdate(event: PlayerUpdateEvent) {
        val sessionController = sessionsByPlayerId[event.playerId] ?: return
        event.steps
            .sortedBy { step -> step.action.actionIndex }
            .forEach { step -> sessionController.onUpdate(event.playerId, listOf(step)) }
    }

    override fun onRecovery(event: RecoveryEvent) {
        val sessionController = sessionsByPlayerId[event.playerId] ?: return
        sessionController.onReset(
            playerId = event.playerId,
            steps = event.steps.sortedBy { step -> step.action.actionIndex },
        )
        showMessage(
            title = "Game recovered",
            message = event.message,
            errorCode = event.errorCode,
        )
    }

    private fun initializeGame(joinedStatesByPlayerId: Map<String, JoinedGameState>) {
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
        _state.update {
            it.copy(
                activeSession = activeSession,
                message = null,
            )
        }
        activeSession.attach()
    }

    override fun dispose() {
        if (isDisposed) {
            return
        }
        isDisposed = true
        joinJob?.cancel()
        eventBusJob?.cancel()
        if (sessionsByPlayerId.isNotEmpty()) {
            viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
                clientGameService.leaveGame(gameId, playerIds)
            }
        }
        eventBusJob = null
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
            runCatching {
                clientGameService.submitAction(gameId, action)
            }.onFailure { error ->
                sessionsByPlayerId[action.playerId]?.clearPendingAction()
                showMessage(
                    title = "Game recovered",
                    message = error.message ?: "Action failed. Your game state was left unchanged.",
                    errorCode = (error as? ErrorCodeException)?.errorCode?.code,
                )
            }
        }
    }

    override fun dismissMessage() {
        _state.update { it.copy(message = null) }
    }

    override fun onTurnChanged(event: TurnChangedEvent) {
        val nextSession = sessionsByPlayerId[event.playerId] ?: return
        val activeSession = _state.value.activeSession

        if (activeSession !== nextSession) {
            activeSession?.detach()
            _state.update { it.copy(activeSession = nextSession) }
        }
        nextSession.attach()
    }

    @Suppress("SameParameterValue")
    private fun showMessage(
        title: String,
        message: String,
        errorCode: String? = null,
    ) {
        _state.update {
            it.copy(
                message = GameUiMessage(
                    title = title,
                    message = message,
                    errorCode = errorCode,
                ),
            )
        }
    }
}

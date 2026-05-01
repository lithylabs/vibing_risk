package com.lithylabs.allies.compose.screens.game

import androidx.lifecycle.*
import com.lithylabs.allies.*
import com.lithylabs.allies.compose.screens.app.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

interface GameController {
    val joinErrorState: StateFlow<String?>
    val sessionControllerState: StateFlow<PlayerSessionController?>
    val events: SharedFlow<GameControllerEvent>
    val sessionController: PlayerSessionController

    fun dispose()
    fun exit()
    fun submitAction(action: GameAction)
}

sealed interface GameControllerEvent {
    data class StateReset(
        val resetActiveSession: Boolean,
    ) : GameControllerEvent
}

class GameControllerImpl(
    private val clientGameService: ClientGameService,
    private val gameId: String,
    private val playerIds: List<Int>,
    private val navController: AppNavController,
) : ViewModel(), GameController {
    private val _joinError = MutableStateFlow<String?>(null)
    override val joinErrorState: StateFlow<String?> = _joinError.asStateFlow()
    private val _events = MutableSharedFlow<GameControllerEvent>(extraBufferCapacity = 16)
    override val events: SharedFlow<GameControllerEvent> = _events.asSharedFlow()
    private var isDisposed = false
    private var joinJob: Job? = null
    private var turnSubscription: EventSubscription? = null

    private val updateListener = object : PlayerUpdateListener {
        override fun update(
            playerId: Int,
            steps: List<GameViewStep>,
        ) {
            val sessionController = sessionsByPlayerId[playerId] ?: return
            steps
                .sortedBy { it.action.actionIndex }
                .forEach { step ->
                    sessionController.update(playerId, listOf(step))
                }
        }

        override fun reset(
            playerId: Int,
            steps: List<GameViewStep>,
        ) {
            val sessionController = sessionsByPlayerId[playerId] ?: return
            sessionController.reset(
                playerId = playerId,
                steps = steps.sortedBy { step -> step.action.actionIndex },
            )
            _events.tryEmit(
                GameControllerEvent.StateReset(
                    resetActiveSession = attachedSessionController === sessionController,
                )
            )
        }
    }
    private val sessionsByPlayerId = mutableMapOf<Int, PlayerSessionController>()
    private val _sessionController = MutableStateFlow<PlayerSessionController?>(null)
    override val sessionControllerState: StateFlow<PlayerSessionController?> = _sessionController.asStateFlow()
    private var attachedSessionController: PlayerSessionController? = null
    override val sessionController: PlayerSessionController
        get() = attachedSessionController ?: error("GameController is not ready")

    init {
        turnSubscription = clientGameService.addPlayerTurnListener { playerId ->
            handleStartTurn(playerId)
        }
        joinJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            runCatching {
                playerIds.associateWith { playerId ->
                    clientGameService.joinGame(gameId, playerId, updateListener)
                }
            }.onSuccess(::initializeGame).onFailure { error ->
                _joinError.value = error.message ?: "Failed to join game"
            }
        }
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
        val attachedSessionController = sessionsByPlayerId[activePlayerId]
            ?: sessionsByPlayerId.getValue(playerIds.first())
        this.attachedSessionController = attachedSessionController
        _sessionController.value = attachedSessionController
        attachedSessionController.attach()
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

    private fun handleStartTurn(playerId: Int) {
        val nextSession = sessionsByPlayerId[playerId] ?: return
        val attachedSessionController = attachedSessionController

        if (attachedSessionController !== nextSession) {
            attachedSessionController?.detach()
            this.attachedSessionController = nextSession
            _sessionController.value = nextSession
        }
        nextSession.attach()
    }
}

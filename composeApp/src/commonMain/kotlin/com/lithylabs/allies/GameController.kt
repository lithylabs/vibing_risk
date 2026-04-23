package com.lithylabs.allies

import androidx.lifecycle.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import com.lithylabs.allies.ui.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class GameController(
    private val clientGameService: ClientGameService,
    private val gameId: String,
    private val playerIds: List<Int>,
    private val navController: AppNavController,
) : ViewModel(), PlayerSessionController.Coordinator {
    private val _playbackSpeed = MutableStateFlow(PlaybackSpeed.Normal)
    val playbackSpeedState: StateFlow<PlaybackSpeed> = _playbackSpeed.asStateFlow()
    private val _isReady = MutableStateFlow(false)
    val isReadyState: StateFlow<Boolean> = _isReady.asStateFlow()
    private val _joinError = MutableStateFlow<String?>(null)
    val joinErrorState: StateFlow<String?> = _joinError.asStateFlow()
    private var isDisposed = false
    private var joinJob: Job? = null

    override val playbackSpeed: PlaybackSpeed
        get() = playbackSpeedState.value

    private val updateListener = object : UpdateListener {
        override fun receive(message: UpdateMessage) {
            val update = (message as? GameUpdateMessage)?.update ?: return
            val sessionController = sessionsByPlayerId[update.playerId] ?: return
            update.steps
                .sortedBy { it.action.actionIndex }
                .forEach { step ->
                    val stepUpdate = PlayerGameUpdate(
                        playerId = update.playerId,
                        steps = listOf(step),
                    )
                    sessionController.receive(GameUpdateMessage(stepUpdate))
                    handleUpdate(stepUpdate)
                }
        }
    }
    private var worldMapValue: MapConfig? = null
    val worldMap: MapConfig
        get() = worldMapValue ?: error("GameController is not ready")
    private val sessionsByPlayerId = mutableMapOf<Int, PlayerSessionController>()
    private var attachedSessionController: PlayerSessionController? = null
    private var lastProcessedActionIndex: Int = -1
    private var mapControllerValue: MapController? = null
    val mapController: MapController
        get() = mapControllerValue ?: error("GameController is not ready")
    private var hudControllerValue: HudController? = null
    val hudController: HudController
        get() = hudControllerValue ?: error("GameController is not ready")

    override val requiresReadyHandoff: Boolean
        get() = sessionsByPlayerId.size > 1

    init {
        joinJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            runCatching {
                clientGameService.joinGame(gameId, playerIds, updateListener)
            }.onSuccess(::initializeGame).onFailure { error ->
                _joinError.value = error.message ?: "Failed to join game"
            }
        }
    }

    private fun initializeGame(joinedGameState: JoinedGameState) {
        worldMapValue = joinedGameState.mapConfig
        sessionsByPlayerId.clear()
        sessionsByPlayerId.putAll(joinedGameState.playerSteps.mapValues { (playerId, steps) ->
            PlayerSessionController(
                playerId = playerId,
                initialView = steps.lastOrNull()?.view ?: error("Missing initial view for player $playerId"),
                initialSteps = steps,
                scope = viewModelScope,
                mapConfig = joinedGameState.mapConfig,
            )
        })
        val attachedSessionController = sessionsByPlayerId[joinedGameState.activePlayerId]
            ?: sessionsByPlayerId.getValue(playerIds.first())
        this.attachedSessionController = attachedSessionController
        lastProcessedActionIndex = joinedGameState.playerSteps.values
            .flatten()
            .maxOfOrNull { it.action.actionIndex }
            ?: -1
        mapControllerValue = MapController(attachedSessionController)
        hudControllerValue = HudController(attachedSessionController, onReady = ::handleReady)
        sessionsByPlayerId.values.forEach(::bindSession)
        attachedSessionController.activate()
        _isReady.value = true
    }

    fun dispose() {
        if (isDisposed) {
            return
        }
        isDisposed = true
        joinJob?.cancel()
        if (_isReady.value) {
            viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
                clientGameService.leaveGame(gameId, playerIds)
            }
        }
        sessionsByPlayerId.values.forEach(PlayerSessionController::dispose)
        mapControllerValue?.dispose()
        hudControllerValue?.dispose()
    }

    fun exit() {
        dispose()
        navController.navHome()
    }

    override fun onCleared() {
        dispose()
    }

    fun setPlaybackSpeed(playbackSpeed: PlaybackSpeed) {
        _playbackSpeed.value = playbackSpeed
    }

    override fun submitAction(
        action: GameAction,
        onResult: (GameActionResult) -> Unit,
    ) {
        if (!_isReady.value) {
            onResult(GameActionResult.Rejected("Game is not ready"))
            return
        }
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = when (val serviceResult = clientGameService.submitAction(gameId, action)) {
                is ClientSubmitActionResult.Accepted -> {
                    if (serviceResult.wasReconciled) {
                        hudControllerValue?.setSwitchOverlayState(SwitchOverlayState.Mismatch())
                    }
                    GameActionResult.Accepted(resolvedAction = serviceResult.resolvedAction)
                }

                is ClientSubmitActionResult.Rejected -> GameActionResult.Rejected(serviceResult.reason)
            }
            onResult(result)
        }
    }

    private fun bindSession(sessionController: PlayerSessionController) {
        sessionController.bindCoordinator(this)
    }

    private fun handleUpdate(update: PlayerGameUpdate) {
        val attachedSessionController = attachedSessionController ?: return
        update.steps
            .sortedBy { it.action.actionIndex }
            .forEach { step ->
                if (step.action.actionIndex <= lastProcessedActionIndex) {
                    return@forEach
                }
                lastProcessedActionIndex = step.action.actionIndex
                when (val action = step.action) {
                    is GameAction.EndTurn -> {
                        if (attachedSessionController.playerId == action.playerId &&
                            attachedSessionController.playerId != action.nextPlayerId
                        ) {
                            attachedSessionController.deactivate()
                        }
                        handleStartTurn(action.nextPlayerId)
                    }

                    else -> Unit
                }
            }
    }

    private fun handleStartTurn(playerId: Int) {
        val attachedSessionController = attachedSessionController ?: return
        val nextSession = sessionsByPlayerId[playerId]
        if (nextSession == null) {
            if (requiresReadyHandoff) {
                hudControllerValue?.setSwitchOverlayState(SwitchOverlayState.PlayerPlaying(playerId))
            }
            return
        }

        if (attachedSessionController !== nextSession) {
            attachedSessionController.deactivate()
            this.attachedSessionController = nextSession
            mapControllerValue?.attachSession(nextSession)
            hudControllerValue?.attachSession(nextSession)
        }
        nextSession.activate()
        if (requiresReadyHandoff) {
            hudControllerValue?.setSwitchOverlayState(SwitchOverlayState.Ready(playerId))
        }
    }

    private fun handleReady() {
        val attachedSessionController = attachedSessionController ?: return
        val hudController = hudControllerValue ?: return
        if (hudController.state.value.switchOverlayState is SwitchOverlayState.Mismatch) {
            hudController.clearSwitchOverlay()
            return
        }
        hudController.setSwitchOverlayState(null)
        attachedSessionController.startReplay()
        if (attachedSessionController.state.value.replayState == ReplayState.Idle) {
            attachedSessionController.showLatest(markViewed = true)
        }
    }
}

package com.lithylabs.allies.compose.screens.game

import androidx.lifecycle.*
import com.lithylabs.allies.*
import com.lithylabs.allies.compose.screens.app.*
import com.lithylabs.allies.compose.screens.game.hud.*
import com.lithylabs.allies.compose.screens.game.map.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

interface GameController {
    val playbackSpeedState: StateFlow<PlaybackSpeed>
    val isReadyState: StateFlow<Boolean>
    val joinErrorState: StateFlow<String?>
    val notificationMessageState: StateFlow<String?>
    val worldMap: MapConfig
    val sessionControllerState: StateFlow<PlayerSessionController?>
    val sessionController: PlayerSessionController
    val mapController: MapController
    val hudController: HudController
    val requiresReadyHandoff: Boolean

    fun dispose()
    fun exit()
    fun setPlaybackSpeed(playbackSpeed: PlaybackSpeed)
    fun dismissNotificationMessage()
    fun submitAction(action: GameAction)
}

class GameControllerImpl(
    private val clientGameService: ClientGameService,
    private val gameId: String,
    private val playerIds: List<Int>,
    private val navController: AppNavController,
) : ViewModel(), GameController {
    private val _playbackSpeed = MutableStateFlow(PlaybackSpeed.Normal)
    override val playbackSpeedState: StateFlow<PlaybackSpeed> = _playbackSpeed.asStateFlow()
    private val _isReady = MutableStateFlow(false)
    override val isReadyState: StateFlow<Boolean> = _isReady.asStateFlow()
    private val _joinError = MutableStateFlow<String?>(null)
    override val joinErrorState: StateFlow<String?> = _joinError.asStateFlow()
    private val _notificationMessage = MutableStateFlow<String?>(null)
    override val notificationMessageState: StateFlow<String?> = _notificationMessage.asStateFlow()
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
            if (attachedSessionController === sessionController) {
                mapControllerValue?.reset()
            }
            _notificationMessage.value = STATE_RESET_NOTIFICATION
        }
    }
    private var worldMapValue: MapConfig? = null
    override val worldMap: MapConfig
        get() = worldMapValue ?: error("GameController is not ready")
    private val sessionsByPlayerId = mutableMapOf<Int, PlayerSessionController>()
    private val _sessionController = MutableStateFlow<PlayerSessionController?>(null)
    override val sessionControllerState: StateFlow<PlayerSessionController?> = _sessionController.asStateFlow()
    private var attachedSessionController: PlayerSessionController? = null
    override val sessionController: PlayerSessionController
        get() = attachedSessionController ?: error("GameController is not ready")
    private var mapControllerValue: MapController? = null
    override val mapController: MapController
        get() = mapControllerValue ?: error("GameController is not ready")
    private var hudControllerValue: HudController? = null
    override val hudController: HudController
        get() = hudControllerValue ?: error("GameController is not ready")

    override val requiresReadyHandoff: Boolean
        get() = sessionsByPlayerId.size > 1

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
        val firstJoinedState = joinedStatesByPlayerId.values.firstOrNull()
            ?: error("No players joined game $gameId")
        worldMapValue = firstJoinedState.mapConfig
        val requiresReadyHandoff = joinedStatesByPlayerId.size > 1
        sessionsByPlayerId.clear()
        sessionsByPlayerId.putAll(joinedStatesByPlayerId.mapValues { (playerId, joinedState) ->
            val steps = joinedState.initialSteps
            PlayerSessionControllerImpl(
                playerId = playerId,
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
        sessionsByPlayerId.values.forEach { sessionController ->
            sessionController.setPlaybackSpeed(playbackSpeedState.value)
        }
        val mapController = MapController(attachedSessionController, firstJoinedState.mapConfig)
        mapControllerValue = mapController
        hudControllerValue = HudController(
            sessionController = attachedSessionController,
            mapController = mapController,
            mapConfig = firstJoinedState.mapConfig,
        )
        attachedSessionController.attach()
        _isReady.value = true
    }

    override fun dispose() {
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
        turnSubscription?.unsubscribe()
        turnSubscription = null
        sessionsByPlayerId.values.forEach(PlayerSessionController::dispose)
        mapControllerValue?.dispose()
        hudControllerValue?.dispose()
    }

    override fun exit() {
        dispose()
        navController.navHome()
    }

    override fun onCleared() {
        dispose()
    }

    override fun setPlaybackSpeed(playbackSpeed: PlaybackSpeed) {
        _playbackSpeed.value = playbackSpeed
        sessionsByPlayerId.values.forEach { sessionController ->
            sessionController.setPlaybackSpeed(playbackSpeed)
        }
    }

    override fun dismissNotificationMessage() {
        _notificationMessage.value = null
    }

    override fun submitAction(action: GameAction) {
        check(_isReady.value) { "Game is not ready" }
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            clientGameService.submitAction(gameId, action)
        }
    }

    private fun handleStartTurn(playerId: Int) {
        val attachedSessionController = attachedSessionController ?: return
        if (attachedSessionController.playerId != playerId) {
            attachedSessionController.detach()
        }
        val nextSession = sessionsByPlayerId[playerId]
        if (nextSession == null) {
            if (requiresReadyHandoff) {
                hudControllerValue?.setPlayerPlayingOverlay(playerId)
            }
            return
        }
        hudControllerValue?.setPlayerPlayingOverlay(null)

        if (attachedSessionController !== nextSession) {
            attachedSessionController.detach()
            this.attachedSessionController = nextSession
            _sessionController.value = nextSession
            mapControllerValue?.attachSession(nextSession)
            hudControllerValue?.attachSession(nextSession)
        }
        nextSession.attach()
    }

    private companion object {
        const val STATE_RESET_NOTIFICATION =
            "State was reset because the server returned a different result. Pending local actions were discarded."
    }
}

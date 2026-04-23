package com.lithylabs.allies

import androidx.lifecycle.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import com.lithylabs.allies.ui.*
import kotlinx.coroutines.flow.*

class GameController(
    private val clientGameService: ClientGameService,
    private val gameId: String,
    private val playerIds: List<Int>,
    private val navController: AppNavController,
) : ViewModel(), PlayerSessionController.Coordinator {
    private val _playbackSpeed = MutableStateFlow(PlaybackSpeed.Normal)
    val playbackSpeedState: StateFlow<PlaybackSpeed> = _playbackSpeed.asStateFlow()
    private var isDisposed = false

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
    private val joinedGameState: JoinedGameState = clientGameService.joinGame(gameId, playerIds, updateListener)
    val worldMap: MapConfig = joinedGameState.mapConfig
    private val sessionsByPlayerId: MutableMap<Int, PlayerSessionController>
    private var attachedSessionController: PlayerSessionController
    private var lastProcessedActionIndex: Int
    val mapController: MapController
    val hudController: HudController

    override val requiresReadyHandoff: Boolean
        get() = sessionsByPlayerId.size > 1

    init {
        sessionsByPlayerId = joinedGameState.playerSteps.mapValuesTo(mutableMapOf()) { (playerId, steps) ->
            PlayerSessionController(
                playerId = playerId,
                initialView = steps.lastOrNull()?.view ?: error("Missing initial view for player $playerId"),
                initialSteps = steps,
                scope = viewModelScope,
                mapConfig = worldMap,
            )
        }
        attachedSessionController = sessionsByPlayerId[joinedGameState.activePlayerId]
            ?: sessionsByPlayerId.getValue(playerIds.first())
        lastProcessedActionIndex = joinedGameState.playerSteps.values
            .flatten()
            .maxOfOrNull { it.action.actionIndex }
            ?: -1
        mapController = MapController(attachedSessionController)
        hudController = HudController(attachedSessionController, onReady = ::handleReady)
        sessionsByPlayerId.values.forEach(::bindSession)
        attachedSessionController.activate()
    }

    fun dispose() {
        if (isDisposed) {
            return
        }
        isDisposed = true
        clientGameService.leaveGame(gameId, playerIds)
        sessionsByPlayerId.values.forEach(PlayerSessionController::dispose)
        mapController.dispose()
        hudController.dispose()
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

    override fun submitAction(action: GameAction): GameActionResult {
        return when (val result = clientGameService.submitAction(gameId, action)) {
            is ClientSubmitActionResult.Accepted -> {
                if (result.wasReconciled) {
                    hudController.setSwitchOverlayState(SwitchOverlayState.Mismatch())
                }
                GameActionResult.Accepted(resolvedAction = result.resolvedAction)
            }

            is ClientSubmitActionResult.Rejected -> GameActionResult.Rejected(result.reason)
        }
    }

    private fun bindSession(sessionController: PlayerSessionController) {
        sessionController.bindCoordinator(this)
    }

    private fun handleUpdate(update: PlayerGameUpdate) {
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
        val nextSession = sessionsByPlayerId[playerId]
        if (nextSession == null) {
            if (requiresReadyHandoff) {
                hudController.setSwitchOverlayState(SwitchOverlayState.PlayerPlaying(playerId))
            }
            return
        }

        if (attachedSessionController !== nextSession) {
            attachedSessionController.deactivate()
            attachedSessionController = nextSession
            mapController.attachSession(nextSession)
            hudController.attachSession(nextSession)
        }
        nextSession.activate()
        if (requiresReadyHandoff) {
            hudController.setSwitchOverlayState(SwitchOverlayState.Ready(playerId))
        }
    }

    private fun handleReady() {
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

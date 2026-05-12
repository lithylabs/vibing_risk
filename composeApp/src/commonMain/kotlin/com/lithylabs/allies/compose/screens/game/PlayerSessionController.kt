package com.lithylabs.allies.compose.screens.game

import androidx.lifecycle.*
import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.*

interface PlayerSessionController {
    val playerId: String
    val state: StateFlow<PlayerSessionUiState>

    fun attach()
    fun detach()
    fun ready()
    fun submitAction(action: GameAction)
    fun showPreviousAction()
    fun showAction(actionIndex: Int)
    fun replayToLatest()
    fun skipToLatest()
    fun setPlaybackSpeed(playbackSpeed: PlaybackSpeed)
    fun clearPendingAction()
    fun onViewListChanged(
        latestActionIndex: Int,
        viewsChangedVersion: Int,
        isReset: Boolean,
    )
    fun dispose()
}

class PlayerSessionControllerImpl(
    override val playerId: String,
    private val mapConfig: MapConfig,
    private val requiresReadyHandoff: Boolean,
    private val gameClient: GameClient,
    private val gameController: GameController,
    private val scope: CoroutineScope,
) : ViewModel(), PlayerSessionController {
    private val allActions: List<GameAction> = gameClient.actions(playerId)

    private var replayJob: Job? = null

    private val _state = MutableStateFlow(initialState())
    override val state: StateFlow<PlayerSessionUiState> = _state.asStateFlow()

    override fun attach() {
        replayJob?.cancel()
        replayJob = null
        val latestActionIndex = currentLatestActionIndex()
        val shouldShowReadyHandoff = state.value.lastViewedActionIndex < latestActionIndex &&
            requiresReadyHandoff
        if (shouldShowReadyHandoff) {
            showActionView(latestActionIndex, isAnimating = false)
        }
        _state.update {
            it.copy(
                isActionPending = false,
                isAttached = true,
                latestActionIndex = latestActionIndex,
                viewsChangedVersion = viewChangedVersion(),
                replayState = if (shouldShowReadyHandoff) {
                    ReplayState.Ready(
                        playerId = playerId,
                        fromActionIndex = it.lastViewedActionIndex + 1,
                        toActionIndex = it.latestActionIndex,
                    )
                } else {
                    ReplayState.Idle
                },
            )
        }
        maybeAutoStartReplay()
    }

    override fun detach() {
        replayJob?.cancel()
        replayJob = null
        _state.update {
            it.copy(
                isAttached = false,
                isActionPending = false,
                replayState = ReplayState.Idle,
            )
        }
    }

    override fun ready() {
        startReplay()
        if (state.value.replayState == ReplayState.Idle) {
            skipToLatest()
        }
    }

    private fun startReplay() {
        if (state.value.replayState !is ReplayState.Ready || replayJob?.isActive == true) {
            return
        }
        launchReplay(
            fromActionIndex = state.value.lastViewedActionIndex + 1,
            delayEveryStep = false,
        )
    }

    private fun launchReplay(
        fromActionIndex: Int,
        delayEveryStep: Boolean,
    ) {
        if (replayJob?.isActive == true) {
            return
        }
        replayJob = scope.launch {
            var nextActionIndex = fromActionIndex
            while (nextActionIndex <= state.value.latestActionIndex) {
                replayStep(
                    actionIndex = nextActionIndex,
                    delayEveryStep = delayEveryStep,
                )?.let { (actionIndex, delayDuration) ->
                    if (delayDuration > Duration.ZERO) {
                        delay(delayDuration)
                    }
                    showActionView(actionIndex, isAnimating = true)
                    markViewed(actionIndex)
                    _state.update {
                        it.copy(
                            replayState = ReplayState.Replaying(
                                currentActionIndex = actionIndex,
                                toActionIndex = it.latestActionIndex,
                            ),
                        )
                    }
                    nextActionIndex = actionIndex + 1
                } ?: break
            }
            _state.update {
                it.copy(
                    isStepAnimating = false,
                    replayState = ReplayState.Idle,
                )
            }
        }
    }

    override fun showPreviousAction() {
        val previousAction = allActions.lastOrNull { action ->
            action.actionIndex < state.value.displayedActionIndex
        } ?: return
        showAction(previousAction.actionIndex)
    }

    override fun showAction(actionIndex: Int) {
        replayJob?.cancel()
        replayJob = null
        if (!showActionView(actionIndex, isAnimating = false)) {
            return
        }
        _state.update {
            it.copy(
                isStepAnimating = false,
                replayState = ReplayState.ViewingHistory(
                    displayedActionIndex = gameClient.displayedActionIndex(playerId),
                    latestActionIndex = it.latestActionIndex,
                ),
            )
        }
    }

    override fun replayToLatest() {
        replayJob?.cancel()
        replayJob = null
        val fromActionIndex = state.value.displayedActionIndex + 1
        if (fromActionIndex > state.value.latestActionIndex) {
            skipToLatest()
            return
        }
        _state.update {
            it.copy(
                replayState = ReplayState.Replaying(
                    currentActionIndex = fromActionIndex,
                    toActionIndex = it.latestActionIndex,
                ),
            )
        }
        launchReplay(
            fromActionIndex = fromActionIndex,
            delayEveryStep = true,
        )
    }

    override fun skipToLatest() {
        replayJob?.cancel()
        replayJob = null
        val latestActionIndex = state.value.latestActionIndex
        showActionView(latestActionIndex, isAnimating = false)
        markViewed(latestActionIndex)
        _state.update {
            it.copy(
                isStepAnimating = false,
                replayState = ReplayState.Idle,
            )
        }
    }

    override fun setPlaybackSpeed(playbackSpeed: PlaybackSpeed) {
        _state.update { it.copy(playbackSpeed = playbackSpeed) }
    }

    override fun clearPendingAction() {
        _state.update { it.copy(isActionPending = false) }
    }

    override fun dispose() {
        replayJob?.cancel()
        replayJob = null
    }

    fun hasUnseenActions(): Boolean =
        state.value.lastViewedActionIndex < state.value.latestActionIndex

    override fun onViewListChanged(
        latestActionIndex: Int,
        viewsChangedVersion: Int,
        isReset: Boolean,
    ) {
        _state.update { it.copy(isActionPending = false) }
        updateTimelineState(
            latestActionIndex = latestActionIndex,
            viewsChangedVersion = viewsChangedVersion,
        )
        if (isReset) {
            replayJob?.cancel()
            replayJob = null
            showActionView(state.value.latestActionIndex, isAnimating = false)
            markViewed(state.value.latestActionIndex)
            _state.update {
                it.copy(
                    isStepAnimating = false,
                    replayState = ReplayState.Idle,
                )
            }
            return
        }
        when {
            !state.value.isAttached -> Unit
            state.value.replayState is ReplayState.Replaying -> {
                val replayingState = state.value.replayState as ReplayState.Replaying
                _state.update {
                    it.copy(replayState = replayingState.copy(toActionIndex = it.latestActionIndex))
                }
            }
            state.value.replayState is ReplayState.Ready -> {
                if (requiresReadyHandoff) {
                    showActionView(state.value.latestActionIndex, isAnimating = false)
                }
                _state.update {
                    it.copy(
                        replayState = ReplayState.Ready(
                            playerId = playerId,
                            fromActionIndex = it.lastViewedActionIndex + 1,
                            toActionIndex = it.latestActionIndex,
                        ),
                    )
                }
            }
            hasUnseenActions() && shouldReplayUpdate() -> {
                if (requiresReadyHandoff) {
                    showActionView(state.value.latestActionIndex, isAnimating = false)
                    _state.update {
                        it.copy(
                            replayState = ReplayState.Ready(
                                playerId = playerId,
                                fromActionIndex = it.lastViewedActionIndex + 1,
                                toActionIndex = it.latestActionIndex,
                            ),
                        )
                    }
                } else {
                    maybeAutoStartReplay()
                }
                return
            }
            else -> {
                skipToLatest()
                return
            }
        }
    }

    private fun initialState(): PlayerSessionUiState {
        val initialDisplayedView = gameClient.displayedView(playerId)
        val initialDisplayedActionIndex = gameClient.displayedActionIndex(playerId)
        return PlayerSessionUiState(
            playerId = playerId,
            mapConfig = mapConfig,
            displayedView = initialDisplayedView,
            allActionsReference = allActions,
            displayedActionIndex = initialDisplayedActionIndex,
            latestActionIndex = currentLatestActionIndex(),
            lastViewedActionIndex = initialDisplayedActionIndex,
            viewsChangedVersion = viewChangedVersion(),
            isStepAnimating = false,
            isAttached = false,
            playbackSpeed = PlaybackSpeed.Normal,
            mode = modeFor(initialDisplayedView),
            replayState = ReplayState.Idle,
            isActionPending = false,
        )
    }

    override fun submitAction(action: GameAction) {
        if (action is GameAction.EndTurn) {
            _state.update { it.copy(isActionPending = true) }
        }
        gameController.submitAction(action.withPlayerId(playerId))
    }

    private fun markViewed(actionIndex: Int) {
        _state.update {
            it.copy(
                lastViewedActionIndex = maxOf(it.lastViewedActionIndex, actionIndex, it.displayedActionIndex),
            )
        }
    }

    private fun showActionView(actionIndex: Int, isAnimating: Boolean): Boolean {
        if (!gameClient.setDisplayActionIndex(playerId, actionIndex)) {
            return false
        }
        val displayedView = gameClient.displayedView(playerId)
        val displayedActionIndex = gameClient.displayedActionIndex(playerId)
        _state.update {
            it.copy(
                displayedView = displayedView,
                displayedActionIndex = displayedActionIndex,
                isStepAnimating = isAnimating,
                mode = modeFor(displayedView),
            )
        }
        return true
    }

    private fun maybeAutoStartReplay() {
        if (!requiresReadyHandoff && hasUnseenActions()) {
            _state.update {
                it.copy(
                    replayState = ReplayState.Replaying(
                        currentActionIndex = it.lastViewedActionIndex + 1,
                        toActionIndex = it.latestActionIndex,
                    ),
                )
            }
            launchReplay(
                fromActionIndex = state.value.lastViewedActionIndex + 1,
                delayEveryStep = false,
            )
        }
    }

    private fun shouldReplayUpdate(): Boolean =
        allActions.any { action ->
            action.actionIndex > state.value.lastViewedActionIndex &&
                action.playerId != playerId
        }

    private fun replayStep(
        actionIndex: Int,
        delayEveryStep: Boolean,
    ): Pair<Int, Duration>? {
        val nextAction = allActions.firstOrNull { it.actionIndex == actionIndex } ?: return null
        val nextPlayerController = state.value.displayedView.playerById[nextAction.playerId]?.controller
        val delayDuration = if (delayEveryStep || nextPlayerController?.isAi() == true) {
            state.value.playbackSpeed.aiActionDelay
        } else {
            Duration.ZERO
        }
        return actionIndex to delayDuration
    }

    private fun currentLatestActionIndex(): Int =
        gameClient.latestActionIndex(playerId)

    private fun viewChangedVersion(): Int =
        gameClient.viewChangedVersion(playerId)

    private fun updateTimelineState(
        latestActionIndex: Int,
        viewsChangedVersion: Int,
    ) {
        _state.update {
            it.copy(
                latestActionIndex = latestActionIndex,
                viewsChangedVersion = viewsChangedVersion,
            )
        }
    }

    private fun modeFor(view: GameView): ClientMode =
        if (view.playerId == playerId) {
            ClientMode.Playing
        } else {
            ClientMode.Watching(view.playerId)
        }

    override fun onCleared() {
        dispose()
    }
}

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
    private val viewList: GameViewList,
    private val requiresReadyHandoff: Boolean,
    private val gameController: GameController,
    private val scope: CoroutineScope,
) : ViewModel(), PlayerSessionController {
    private val allSteps: List<GameViewStep> = viewList.steps
    private val initialDisplayedStep = allSteps.lastOrNull() ?: error("Missing initial view for player $playerId")

    private var replayJob: Job? = null

    private val _state = MutableStateFlow(initialState())
    override val state: StateFlow<PlayerSessionUiState> = _state.asStateFlow()

    override fun attach() {
        replayJob?.cancel()
        replayJob = null
        _state.update {
            it.copy(
                isActionPending = false,
                isAttached = true,
                replayState = if (it.lastViewedActionIndex < it.latestActionIndex && requiresReadyHandoff) {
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
                    val displayedStep = stepAtOrBefore(actionIndex) ?: return@let
                    showStep(displayedStep, isAnimating = true)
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
        val previousStep = allSteps.lastOrNull { step ->
            step.action.actionIndex < state.value.displayedActionIndex
        } ?: return
        showAction(previousStep.action.actionIndex)
    }

    override fun showAction(actionIndex: Int) {
        replayJob?.cancel()
        replayJob = null
        val displayedStep = stepAtOrBefore(actionIndex) ?: return
        showStep(displayedStep, isAnimating = false)
        _state.update {
            it.copy(
                isStepAnimating = false,
                replayState = ReplayState.ViewingHistory(
                    displayedActionIndex = displayedStep.action.actionIndex,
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
        stepAtOrBefore(latestActionIndex)?.let { step ->
            showStep(step, isAnimating = false)
        }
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
        refreshDisplayedStep()
        if (isReset) {
            replayJob?.cancel()
            replayJob = null
            stepAtOrBefore(state.value.latestActionIndex)?.let { step ->
                showStep(step, isAnimating = false)
            }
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
        return PlayerSessionUiState(
            playerId = playerId,
            mapConfig = mapConfig,
            gameView = initialDisplayedStep.view,
            currentState = initialDisplayedStep.view,
            allStepsReference = allSteps,
            displayedStep = initialDisplayedStep,
            latestActionIndex = currentLatestActionIndex(),
            lastViewedActionIndex = initialDisplayedStep.action.actionIndex,
            viewsChangedVersion = viewList.viewsChangedVersion,
            isStepAnimating = false,
            isAttached = false,
            playbackSpeed = PlaybackSpeed.Normal,
            mode = modeFor(initialDisplayedStep.view),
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

    private fun showStep(displayedStep: GameViewStep, isAnimating: Boolean) {
        _state.update {
            it.copy(
                gameView = displayedStep.view,
                currentState = displayedStep.view,
                displayedStep = displayedStep,
                isStepAnimating = isAnimating,
                mode = modeFor(displayedStep.view),
            )
        }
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
        allSteps.any { step ->
            step.action.actionIndex > state.value.lastViewedActionIndex &&
                step.action.playerId != playerId
        }

    private fun replayStep(
        actionIndex: Int,
        delayEveryStep: Boolean,
    ): Pair<Int, Duration>? {
        val nextStep = allSteps.firstOrNull { it.action.actionIndex == actionIndex } ?: return null
        val nextPlayerController = nextStep.view.playerById[nextStep.action.playerId]?.controller
        val delayDuration = if (delayEveryStep || nextPlayerController?.isAi() == true) {
            state.value.playbackSpeed.aiActionDelay
        } else {
            Duration.ZERO
        }
        return actionIndex to delayDuration
    }

    private fun refreshDisplayedStep() {
        val displayedStep = allSteps.firstOrNull { step ->
            step.action.actionIndex == state.value.displayedActionIndex
        } ?: state.value.displayedStep
        _state.update {
            it.copy(
                gameView = displayedStep.view,
                currentState = displayedStep.view,
                displayedStep = displayedStep,
                mode = modeFor(displayedStep.view),
            )
        }
    }

    private fun stepAtOrBefore(actionIndex: Int): GameViewStep? =
        allSteps.lastOrNull { step -> step.action.actionIndex <= actionIndex }

    private fun currentLatestActionIndex(): Int =
        allSteps.lastOrNull()?.action?.actionIndex ?: -1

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

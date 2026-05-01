package com.lithylabs.allies.compose.screens.game

import androidx.lifecycle.*
import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.*

interface PlayerSessionController : PlayerUpdateListener {
    val playerId: Int
    val state: StateFlow<PlayerSessionUiState>

    fun attach()
    fun detach()
    fun ready()
    fun submitAction(action: GameAction)
    fun setPlaybackSpeed(playbackSpeed: PlaybackSpeed)
    fun dispose()
}

class PlayerSessionControllerImpl(
    override val playerId: Int,
    private val mapConfig: MapConfig,
    initialSteps: List<GameViewStep>,
    private val requiresReadyHandoff: Boolean,
    private val gameController: GameController,
    private val scope: CoroutineScope,
) : ViewModel(), PlayerSessionController {
    private val allSteps: MutableList<GameViewStep> = initialSteps.toMutableList()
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
            showLatest(markViewed = true)
        }
    }

    private fun startReplay() {
        if (state.value.replayState !is ReplayState.Ready || replayJob?.isActive == true) {
            return
        }
        launchReplay()
    }

    private fun launchReplay() {
        if (replayJob?.isActive == true) {
            return
        }
        replayJob = scope.launch {
            while (hasUnseenActions()) {
                nextReplayStep()?.let { (actionIndex, delayDuration) ->
                    if (delayDuration > Duration.ZERO) {
                        delay(delayDuration)
                    }
                    showAction(actionIndex, isAnimating = true)
                    markViewed(actionIndex)
                    _state.update {
                        it.copy(
                            replayState = ReplayState.Replaying(
                                currentActionIndex = actionIndex,
                                toActionIndex = it.latestActionIndex,
                            ),
                        )
                    }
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

    fun showLatest(markViewed: Boolean) {
        val latestActionIndex = state.value.latestActionIndex
        showAction(latestActionIndex, isAnimating = false)
        if (markViewed || state.value.lastViewedActionIndex < state.value.displayedActionIndex) {
            markViewed(latestActionIndex)
        }
        if (state.value.replayState !is ReplayState.Replaying) {
            _state.update { it.copy(replayState = ReplayState.Idle) }
        }
    }

    fun markViewed(actionIndex: Int) {
        _state.update {
            it.copy(
                lastViewedActionIndex = maxOf(it.lastViewedActionIndex, actionIndex, it.displayedActionIndex),
            )
        }
    }

    override fun setPlaybackSpeed(playbackSpeed: PlaybackSpeed) {
        _state.update { it.copy(playbackSpeed = playbackSpeed) }
    }

    override fun dispose() {
        replayJob?.cancel()
        replayJob = null
    }

    fun hasUnseenActions(): Boolean =
        state.value.lastViewedActionIndex < state.value.latestActionIndex

    override fun onUpdate(
        playerId: Int,
        steps: List<GameViewStep>,
    ) {
        if (playerId != this.playerId || steps.isEmpty()) {
            return
        }
        _state.update { it.copy(isActionPending = false) }
        mergeUpdatedSteps(steps)
        updateTimelineState(resetActionIndex = null)
        refreshDisplayedStep()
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
            hasUnseenActions() && shouldReplayUpdate(steps) -> {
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
                showLatest(markViewed = true)
                return
            }
        }
    }

    override fun onReset(
        playerId: Int,
        steps: List<GameViewStep>,
    ) {
        if (playerId != this.playerId || steps.isEmpty()) {
            return
        }
        replayJob?.cancel()
        replayJob = null
        _state.update { it.copy(isActionPending = false) }
        val resetActionIndex = replaceFromReset(steps)
        markViewed(state.value.latestActionIndex)
        _state.update {
            it.copy(
                isStepAnimating = false,
                replayState = ReplayState.Idle,
                resetActionIndex = resetActionIndex,
            )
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

    private fun showAction(
        actionIndex: Int,
        isAnimating: Boolean,
    ) {
        val displayedStep = stepAtOrBefore(actionIndex) ?: state.value.displayedStep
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
            launchReplay()
        }
    }

    private fun shouldReplayUpdate(steps: List<GameViewStep>): Boolean =
        steps.any { step -> step.action.playerId != playerId }

    private fun nextReplayStep(): Pair<Int, Duration>? {
        if (!hasUnseenActions()) {
            return null
        }
        val nextActionIndex = state.value.lastViewedActionIndex + 1
        val nextStep = allSteps.firstOrNull { it.action.actionIndex == nextActionIndex } ?: return null
        val nextPlayerController = nextStep.view.playerById[nextStep.action.playerId]?.controller
        val delayDuration = if (nextPlayerController?.isAi() == true) {
            state.value.playbackSpeed.aiActionDelay
        } else {
            Duration.ZERO
        }
        return nextActionIndex to delayDuration
    }

    private fun mergeUpdatedSteps(incomingSteps: List<GameViewStep>) {
        if (incomingSteps.isEmpty()) {
            return
        }
        incomingSteps.forEach { step ->
            val existingIndex = allSteps.indexOfFirst { existingStep ->
                existingStep.action.actionIndex == step.action.actionIndex
            }
            when {
                existingIndex >= 0 -> allSteps[existingIndex] = step
                allSteps.lastOrNull()?.action?.actionIndex?.let { step.action.actionIndex > it } != false ->
                    allSteps += step
                else -> {
                    val insertIndex = allSteps.indexOfFirst { existingStep ->
                        existingStep.action.actionIndex > step.action.actionIndex
                    }
                    if (insertIndex >= 0) {
                        allSteps.add(insertIndex, step)
                    } else {
                        allSteps += step
                    }
                }
            }
        }
    }

    private fun replaceFromReset(incomingSteps: List<GameViewStep>): Int {
        val firstIncomingActionIndex = incomingSteps.minOf { step -> step.action.actionIndex }
        allSteps.removeAll { step -> step.action.actionIndex >= firstIncomingActionIndex }
        allSteps += incomingSteps
        updateTimelineState(resetActionIndex = firstIncomingActionIndex)
        showAction(currentLatestActionIndex(), isAnimating = false)
        return firstIncomingActionIndex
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
                latestActionIndex = state.value.latestActionIndex,
                mode = modeFor(displayedStep.view),
            )
        }
    }

    private fun stepAtOrBefore(actionIndex: Int): GameViewStep? =
        allSteps.lastOrNull { step -> step.action.actionIndex <= actionIndex }

    private fun currentLatestActionIndex(): Int =
        allSteps.lastOrNull()?.action?.actionIndex ?: -1

    private fun updateTimelineState(resetActionIndex: Int?) {
        _state.update {
            it.copy(
                latestActionIndex = currentLatestActionIndex(),
                resetActionIndex = resetActionIndex,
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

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
    val displayedActionIndex: Int
    val latestActionIndex: Int

    fun addStateListener(listener: (PlayerSessionUiState) -> Unit): () -> Unit
    fun attach()
    fun detach()
    fun ready()
    fun submitAction(action: GameAction)
    fun showLatest(markViewed: Boolean)
    fun markViewed(actionIndex: Int)
    fun setPlaybackSpeed(playbackSpeed: PlaybackSpeed)
    fun dispose()
    fun hasUnseenActions(): Boolean
}

class PlayerSessionControllerImpl(
    override val playerId: Int,
    private val mapConfig: MapConfig,
    initialSteps: List<GameViewStep>,
    private val requiresReadyHandoff: Boolean,
    private val gameController: GameController,
    private val scope: CoroutineScope,
) : ViewModel(), PlayerSessionController {
    /**
     * Full ordered timeline known by this client.
     *
     * Server/client updates are merged here immediately, even when the UI is
     * still displaying an older state. Action indexes are zero-based; the
     * initial start-game step has action index `0`.
     */
    private var allActionSteps = initialSteps

    /**
     * Step currently rendered by the map and HUD.
     *
     * This may lag behind [allActionSteps] while replay is waiting or while a
     * player is inspecting history. [displayedActionIndex] is derived from this
     * step rather than stored separately.
     */
    private var displayedStep = initialSteps.lastOrNull() ?: error("Missing initial view for player $playerId")

    /**
     * Last action index the player has actually caught up to.
     *
     * Replay resumes from this index plus one. This value should never be less
     * than [displayedActionIndex]; animation progress is tracked separately by
     * [isStepAnimating].
     */
    var lastViewedActionIndex: Int = displayedStep.action.actionIndex
        private set

    private var isStepAnimating = false
    private var isAttached = false
    private var isActionPending = false
    private var playbackSpeed = PlaybackSpeed.Normal
    private var replayState: ReplayState = ReplayState.Idle
    private var replayJob: Job? = null
    private val listeners = mutableSetOf<(PlayerSessionUiState) -> Unit>()

    private val _state = MutableStateFlow(buildState())
    override val state: StateFlow<PlayerSessionUiState> = _state.asStateFlow()

    override val displayedActionIndex: Int
        get() = displayedStep.action.actionIndex
    override val latestActionIndex: Int
        get() = allActionSteps.lastOrNull()?.action?.actionIndex ?: -1

    override fun addStateListener(listener: (PlayerSessionUiState) -> Unit): () -> Unit {
        listeners += listener
        listener(state.value)
        return { listeners -= listener }
    }

    override fun attach() {
        isActionPending = false
        replayJob?.cancel()
        replayJob = null
        isAttached = true
        replayState = if (hasUnseenActions() && requiresReadyHandoff) {
            ReplayState.Ready(
                playerId = playerId,
                fromActionIndex = lastViewedActionIndex + 1,
                toActionIndex = latestActionIndex,
            )
        } else {
            ReplayState.Idle
        }
        publishState()
        maybeAutoStartReplay()
    }

    override fun detach() {
        isAttached = false
        isActionPending = false
        replayJob?.cancel()
        replayJob = null
        replayState = ReplayState.Idle
        publishState()
    }

    override fun ready() {
        startReplay()
        if (state.value.replayState == ReplayState.Idle) {
            showLatest(markViewed = true)
        }
    }

    private fun startReplay() {
        if (replayState !is ReplayState.Ready || replayJob?.isActive == true) {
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
                    replayState = ReplayState.Replaying(
                        currentActionIndex = actionIndex,
                        toActionIndex = latestActionIndex,
                    )
                    publishState()
                } ?: break
            }
            isStepAnimating = false
            replayState = ReplayState.Idle
            publishState()
        }
    }

    override fun showLatest(markViewed: Boolean) {
        showAction(latestActionIndex, isAnimating = false)
        if (markViewed || lastViewedActionIndex < displayedActionIndex) {
            markViewed(latestActionIndex)
        }
        if (replayState !is ReplayState.Replaying) {
            replayState = ReplayState.Idle
        }
        publishState()
    }

    override fun markViewed(actionIndex: Int) {
        lastViewedActionIndex = maxOf(lastViewedActionIndex, actionIndex, displayedActionIndex)
    }

    override fun setPlaybackSpeed(playbackSpeed: PlaybackSpeed) {
        this.playbackSpeed = playbackSpeed
        publishState()
    }

    override fun dispose() {
        replayJob?.cancel()
        replayJob = null
        listeners.clear()
    }

    override fun hasUnseenActions(): Boolean =
        lastViewedActionIndex < latestActionIndex

    override fun onUpdate(
        playerId: Int,
        steps: List<GameViewStep>,
    ) {
        if (playerId != this.playerId || steps.isEmpty()) {
            return
        }
        isActionPending = false
        allActionSteps = mergeUpdatedSteps(allActionSteps, steps)
        refreshDisplayedStep()
        when {
            !isAttached -> Unit
            replayState is ReplayState.Replaying -> {
                val replayingState = replayState as ReplayState.Replaying
                replayState = replayingState.copy(toActionIndex = latestActionIndex)
            }
            replayState is ReplayState.Ready -> {
                replayState = ReplayState.Ready(
                    playerId = playerId,
                    fromActionIndex = lastViewedActionIndex + 1,
                    toActionIndex = latestActionIndex,
                )
            }
            hasUnseenActions() && shouldReplayUpdate(steps) -> {
                if (requiresReadyHandoff) {
                    replayState = ReplayState.Ready(
                        playerId = playerId,
                        fromActionIndex = lastViewedActionIndex + 1,
                        toActionIndex = latestActionIndex,
                    )
                    publishState()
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
        publishState()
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
        isActionPending = false
        allActionSteps = replaceFromReset(allActionSteps, steps)
        displayedStep = allActionSteps.lastOrNull() ?: displayedStep
        isStepAnimating = false
        markViewed(latestActionIndex)
        replayState = ReplayState.Idle
        publishState()
    }

    private fun buildState(): PlayerSessionUiState {
        val currentState = displayedStep.view
        return PlayerSessionUiState(
            playerId = playerId,
            mapConfig = mapConfig,
            gameView = displayedStep.view,
            currentState = currentState,
            allActionSteps = allActionSteps,
            displayedStep = displayedStep,
            displayedActionIndex = displayedActionIndex,
            lastViewedActionIndex = lastViewedActionIndex,
            isStepAnimating = isStepAnimating,
            isAttached = isAttached,
            playbackSpeed = playbackSpeed,
            mode = if (currentState.playerId == playerId) ClientMode.Playing else ClientMode.Watching(currentState.playerId),
            replayState = replayState,
            isActionPending = isActionPending,
        )
    }

    private fun publishState() {
        val updatedState = buildState()
        _state.value = updatedState
        listeners.forEach { it(updatedState) }
    }

    override fun submitAction(action: GameAction) {
        if (action is GameAction.EndTurn) {
            isActionPending = true
            publishState()
        }
        gameController.submitAction(action.withPlayerId(playerId))
    }

    private fun showAction(
        actionIndex: Int,
        isAnimating: Boolean,
    ) {
        displayedStep = stepAtOrBefore(actionIndex) ?: displayedStep
        isStepAnimating = isAnimating
    }

    private fun maybeAutoStartReplay() {
        if (!requiresReadyHandoff && hasUnseenActions()) {
            replayState = ReplayState.Replaying(
                currentActionIndex = lastViewedActionIndex + 1,
                toActionIndex = latestActionIndex,
            )
            publishState()
            launchReplay()
        }
    }

    private fun shouldReplayUpdate(steps: List<GameViewStep>): Boolean =
        steps.any { step -> step.action.playerId != playerId }

    private fun nextReplayStep(): Pair<Int, Duration>? {
        if (!hasUnseenActions()) {
            return null
        }
        val nextActionIndex = lastViewedActionIndex + 1
        val nextStep = allActionSteps.firstOrNull { it.action.actionIndex == nextActionIndex } ?: return null
        val nextPlayerController = nextStep.view.playerById[nextStep.action.playerId]?.controller
        val delayDuration = if (nextPlayerController?.isAi() == true) {
            playbackSpeed.aiActionDelay
        } else {
            Duration.ZERO
        }
        return nextActionIndex to delayDuration
    }

    private fun mergeUpdatedSteps(
        existingSteps: List<GameViewStep>,
        incomingSteps: List<GameViewStep>,
    ): List<GameViewStep> {
        if (incomingSteps.isEmpty()) {
            return existingSteps
        }
        val stepsByActionIndex = existingSteps.associateByTo(linkedMapOf()) { it.action.actionIndex }
        incomingSteps.forEach { step ->
            stepsByActionIndex[step.action.actionIndex] = step
        }
        return stepsByActionIndex.values.sortedBy { it.action.actionIndex }
    }

    private fun replaceFromReset(
        existingSteps: List<GameViewStep>,
        incomingSteps: List<GameViewStep>,
    ): List<GameViewStep> {
        val firstIncomingActionIndex = incomingSteps.minOf { step -> step.action.actionIndex }
        return existingSteps
            .filter { step -> step.action.actionIndex < firstIncomingActionIndex } + incomingSteps
    }

    private fun refreshDisplayedStep() {
        displayedStep = allActionSteps.firstOrNull { step ->
            step.action.actionIndex == displayedActionIndex
        } ?: displayedStep
    }

    private fun stepAtOrBefore(actionIndex: Int): GameViewStep? =
        allActionSteps.lastOrNull { step -> step.action.actionIndex <= actionIndex }

    override fun onCleared() {
        dispose()
    }
}

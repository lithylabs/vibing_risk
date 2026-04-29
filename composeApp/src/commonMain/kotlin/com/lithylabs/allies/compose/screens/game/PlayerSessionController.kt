package com.lithylabs.allies.compose.screens.game

import androidx.lifecycle.*
import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.*

interface PlayerSessionController : PlayerUpdateListener {
    val playerId: Int
    val state: StateFlow<PlayerSessionUiState>
    val visibleActionIndex: Int
    val latestActionIndex: Int

    fun bindCoordinator(coordinator: Coordinator)
    fun addStateListener(listener: (PlayerSessionUiState) -> Unit): () -> Unit
    fun activate()
    fun deactivate()
    fun submitAction(action: GameAction, onSuccess: (GameAction?) -> Unit = {})
    fun startReplay()
    fun showLatest(markViewed: Boolean)
    fun markViewed(actionIndex: Int)
    fun dispose()
    fun hasUnseenActions(): Boolean

    interface Coordinator {
        val requiresReadyHandoff: Boolean
        val playbackSpeed: PlaybackSpeed
        fun submitAction(action: GameAction, onSuccess: (GameAction?) -> Unit = {})
    }
}

class PlayerSessionControllerImpl(
    override val playerId: Int,
    initialSteps: List<GameViewStep>,
    private val scope: CoroutineScope,
) : ViewModel(), PlayerSessionController {
    private var coordinator: PlayerSessionController.Coordinator? = null
    private var visibleSteps = initialSteps
    private var latestSteps = initialSteps
    private var isActive = false
    private var isActionPending = false
    private var replayState: ReplayState = ReplayState.Idle
    private var replayJob: Job? = null
    private val listeners = mutableSetOf<(PlayerSessionUiState) -> Unit>()
    var lastViewedStep: Int = initialSteps.lastOrNull()?.action?.actionIndex ?: -1
        private set

    private var currentView: GameView =
        initialSteps.lastOrNull()?.view ?: error("Missing initial view for player $playerId")

    private val _state = MutableStateFlow(buildState())
    override val state: StateFlow<PlayerSessionUiState> = _state.asStateFlow()

    override val visibleActionIndex: Int
        get() = visibleSteps.lastOrNull()?.action?.actionIndex ?: -1
    override val latestActionIndex: Int
        get() = latestSteps.lastOrNull()?.action?.actionIndex ?: -1

    override fun bindCoordinator(coordinator: PlayerSessionController.Coordinator) {
        this.coordinator = coordinator
        publishState()
    }

    override fun addStateListener(listener: (PlayerSessionUiState) -> Unit): () -> Unit {
        listeners += listener
        listener(state.value)
        return { listeners -= listener }
    }

    override fun activate() {
        isActionPending = false
        replayJob?.cancel()
        replayJob = null
        isActive = true
        replayState = if (hasUnseenActions()) {
            ReplayState.Ready(
                playerId = playerId,
                fromActionIndex = visibleActionIndex + 1,
                toActionIndex = latestActionIndex,
            )
        } else {
            ReplayState.Idle
        }
        publishState()
        maybeAutoStartReplay()
    }

    override fun deactivate() {
        isActive = false
        isActionPending = false
        replayJob?.cancel()
        replayJob = null
        replayState = ReplayState.Idle
        publishState()
    }

    override fun startReplay() {
        if (replayState !is ReplayState.Ready || replayJob?.isActive == true) {
            return
        }

        replayJob = scope.launch {
            while (hasUnseenActions()) {
                nextReplayStep()?.let { (actionIndex, delayDuration) ->
                    if (delayDuration > Duration.ZERO) {
                        delay(delayDuration)
                    }
                    showThrough(actionIndex)
                    replayState = ReplayState.Replaying(
                        currentActionIndex = actionIndex,
                        toActionIndex = latestActionIndex,
                    )
                    publishState()
                } ?: break
            }
            markViewed(visibleActionIndex)
            replayState = ReplayState.Idle
            publishState()
        }
    }

    override fun showLatest(markViewed: Boolean) {
        showThrough(latestActionIndex)
        if (markViewed) {
            markViewed(latestActionIndex)
        }
        if (replayState !is ReplayState.Replaying) {
            replayState = ReplayState.Idle
        }
        publishState()
    }

    override fun markViewed(actionIndex: Int) {
        lastViewedStep = maxOf(lastViewedStep, actionIndex)
    }

    override fun dispose() {
        replayJob?.cancel()
        replayJob = null
        listeners.clear()
    }

    override fun hasUnseenActions(): Boolean =
        visibleActionIndex < latestActionIndex

    override fun update(
        playerId: Int,
        steps: List<GameViewStep>,
    ) {
        if (playerId != this.playerId || steps.isEmpty()) {
            return
        }
        isActionPending = false
        latestSteps = mergeUpdatedSteps(latestSteps, steps)
        visibleSteps = replaceVisibleSteps(visibleSteps, steps)
        when {
            !isActive -> Unit
            replayState is ReplayState.Replaying -> {
                val replayingState = replayState as ReplayState.Replaying
                replayState = replayingState.copy(toActionIndex = latestActionIndex)
            }
            replayState is ReplayState.Ready -> {
                replayState = ReplayState.Ready(
                    playerId = playerId,
                    fromActionIndex = visibleActionIndex + 1,
                    toActionIndex = latestActionIndex,
                )
            }
            hasUnseenActions() && shouldReplayUpdate(steps) -> {
                replayState = ReplayState.Ready(
                    playerId = playerId,
                    fromActionIndex = visibleActionIndex + 1,
                    toActionIndex = latestActionIndex,
                )
                publishState()
                maybeAutoStartReplay()
                return
            }
            else -> {
                showLatest(markViewed = true)
                return
            }
        }
        publishState()
    }

    override fun reset(
        playerId: Int,
        steps: List<GameViewStep>,
    ) {
        if (playerId != this.playerId || steps.isEmpty()) {
            return
        }
        replayJob?.cancel()
        replayJob = null
        isActionPending = false
        latestSteps = replaceFromReset(latestSteps, steps)
        visibleSteps = latestSteps
        currentView = latestSteps.lastOrNull()?.view ?: currentView
        markViewed(latestActionIndex)
        replayState = ReplayState.Idle
        publishState()
    }

    private fun buildState(): PlayerSessionUiState {
        val currentState = currentView
        return PlayerSessionUiState(
            playerId = playerId,
            gameView = currentView,
            currentState = currentState,
            steps = visibleSteps,
            isActive = isActive,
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

    override fun submitAction(
        action: GameAction,
        onSuccess: (GameAction?) -> Unit,
    ) {
        val coordinator = coordinator ?: error("PlayerSessionController coordinator is not bound")
        if (action is GameAction.EndTurn) {
            isActionPending = true
            publishState()
        }
        coordinator.submitAction(action.withPlayerId(playerId)) { resolvedAction ->
            isActionPending = false
            publishState()
            onSuccess(resolvedAction)
        }
    }

    private fun showThrough(actionIndex: Int) {
        val nextVisibleSteps = latestSteps.filter { step -> step.action.actionIndex <= actionIndex }
        currentView = if (actionIndex >= latestActionIndex) {
            latestSteps.lastOrNull()?.view ?: currentView
        } else {
            nextVisibleSteps.lastOrNull()?.view ?: currentView
        }
        visibleSteps = nextVisibleSteps
    }

    private fun maybeAutoStartReplay() {
        val coordinator = coordinator ?: return
        if (!coordinator.requiresReadyHandoff && replayState is ReplayState.Ready) {
            startReplay()
        }
    }

    private fun shouldReplayUpdate(steps: List<GameViewStep>): Boolean =
        steps.any { step -> step.action.playerId != playerId }

    private fun nextReplayStep(): Pair<Int, Duration>? {
        if (!hasUnseenActions()) {
            return null
        }
        val nextActionIndex = visibleActionIndex + 1
        val nextStep = latestSteps.firstOrNull { it.action.actionIndex == nextActionIndex } ?: return null
        val nextPlayerController = nextStep.view.playerById[nextStep.action.playerId]?.controller
        val delayDuration = if (nextPlayerController?.isAi() == true) {
            coordinator?.playbackSpeed?.aiActionDelay ?: PlaybackSpeed.Normal.aiActionDelay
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

    private fun replaceVisibleSteps(
        existingSteps: List<GameViewStep>,
        incomingSteps: List<GameViewStep>,
    ): List<GameViewStep> {
        if (incomingSteps.isEmpty()) {
            return existingSteps
        }
        val incomingByActionIndex = incomingSteps.associateBy { it.action.actionIndex }
        return existingSteps.map { step ->
            incomingByActionIndex[step.action.actionIndex] ?: step
        }
    }

    private fun replaceFromReset(
        existingSteps: List<GameViewStep>,
        incomingSteps: List<GameViewStep>,
    ): List<GameViewStep> {
        val firstIncomingActionIndex = incomingSteps.minOf { step -> step.action.actionIndex }
        return existingSteps
            .filter { step -> step.action.actionIndex < firstIncomingActionIndex } + incomingSteps
    }

    override fun onCleared() {
        dispose()
    }
}

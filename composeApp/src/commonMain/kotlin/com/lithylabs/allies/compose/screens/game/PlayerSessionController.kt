package com.lithylabs.allies.compose.screens.game

import androidx.lifecycle.*
import com.lithylabs.allies.*
import com.lithylabs.allies.compose.screens.game.hud.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import com.lithylabs.allies.shared.ui.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.*

class PlayerSessionController(
    val playerId: Int,
    initialSteps: List<GameViewStep>,
    private val scope: CoroutineScope,
    private val mapConfig: MapConfig,
) : ViewModel(), PlayerUpdateListener {

    interface Coordinator {
        val requiresReadyHandoff: Boolean
        val playbackSpeed: PlaybackSpeed
        fun submitAction(action: GameAction, onSuccess: (GameAction?) -> Unit = {})
    }

    private var coordinator: Coordinator? = null
    private var visibleSteps = initialSteps
    private var latestSteps = initialSteps
    private var uiState = UiState()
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
    val state: StateFlow<PlayerSessionUiState> = _state.asStateFlow()

    val visibleActionIndex: Int
        get() = visibleSteps.lastOrNull()?.action?.actionIndex ?: -1
    val latestActionIndex: Int
        get() = latestSteps.lastOrNull()?.action?.actionIndex ?: -1

    fun bindCoordinator(coordinator: Coordinator) {
        this.coordinator = coordinator
        publishState()
    }

    fun addStateListener(listener: (PlayerSessionUiState) -> Unit): () -> Unit {
        listeners += listener
        listener(state.value)
        return { listeners -= listener }
    }

    fun activate() {
        uiState = UiState()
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

    fun deactivate() {
        isActive = false
        isActionPending = false
        replayJob?.cancel()
        replayJob = null
        replayState = ReplayState.Idle
        uiState = UiState()
        publishState()
    }

    fun clickCountry(countryId: String, isDoubleClick: Boolean) {
        val sessionState = state.value
        if (!sessionState.inputEnabled) {
            return
        }

        if (sessionState.currentState.phase == TurnPhase.Fortify && hasPendingFortify(sessionState)) {
            return
        }

        val result = UiLogic.clickCountry(
            uiState = uiState,
            currentState = sessionState.currentState,
            mapConfig = mapConfig,
            country = countryId,
            actionIndex = GameLogic.nextActionIndex(sessionState.actions),
            isDoubleClick = isDoubleClick,
        )
        if (result.action == null && result.uiState == uiState) {
            clearSelection()
            return
        }

        uiState = result.uiState
        publishState()

        result.action?.let { action ->
            submitAction(action, ::handleActionResult)
        }
    }

    fun clickEmptyMap() {
        val sessionState = state.value
        if (!sessionState.inputEnabled) {
            return
        }

        if (sessionState.currentState.phase == TurnPhase.Fortify && hasPendingFortify(sessionState)) {
            return
        }
        clearSelection()
    }

    fun endPhase() {
        val sessionState = state.value
        if (!sessionState.inputEnabled) {
            return
        }

        val actionIndex = GameLogic.nextActionIndex(sessionState.actions)
        val action = when (sessionState.currentState.phase) {
            TurnPhase.Draft -> GameAction.EndDraft(actionIndex)
            TurnPhase.Attack -> GameAction.EndAttack(actionIndex)
            TurnPhase.Fortify -> {
                if (hasPendingFortify(sessionState)) {
                    submitPendingFortify(sessionState) {
                        submitAction(GameAction.EndTurn(GameLogic.nextActionIndex(state.value.actions))) {
                            uiState = UiState()
                            publishState()
                        }
                    }
                    return
                }
                GameAction.EndTurn(GameLogic.nextActionIndex(state.value.actions))
            }
        }
        submitAction(action) {
            uiState = UiState()
            publishState()
        }
    }

    fun tradeCards(cards: List<RiskCard>) {
        val sessionState = state.value
        if (!sessionState.inputEnabled) {
            return
        }

        submitAction(
            GameAction.TradeCards(
                actionIndex = GameLogic.nextActionIndex(sessionState.actions),
                cardIds = cards.map { it.id },
            )
        ) {
            uiState = uiState.copy(troopSliderValue = 1)
            publishState()
        }
    }

    fun changeTroopSlider(value: Int) {
        val sessionState = state.value
        if (!sessionState.inputEnabled) {
            return
        }

        val latestAttack = latestConqueredAttack(sessionState)
        if (latestAttack != null) {
            val movableTroops = latestAttack.attackerTroops - latestAttack.attackerLosses
            val movedTroops = value.coerceIn(1, movableTroops - 1)
            submitAction(
                GameAction.AdjustAttackMove(
                    actionIndex = GameLogic.nextActionIndex(sessionState.actions),
                    attackerCountry = latestAttack.attackerCountry,
                    defenderCountry = latestAttack.defenderCountry,
                    remainingTroops = movableTroops - movedTroops,
                    movedTroops = movedTroops,
                )
            )
        }

        if (sessionState.currentState.phase == TurnPhase.Draft) {
            val selectedCountry = uiState.selectedCountry
            if (selectedCountry != null &&
                sessionState.currentState.map[selectedCountry]?.ownerId == sessionState.currentState.playerId
            ) {
                val draftedTroops = GameLogic.currentDraftTroopsByCountry(
                    actions = sessionState.actions,
                    currentState = sessionState.currentState,
                )[selectedCountry] ?: 0
                val maxTroops = draftedTroops + sessionState.currentState.resources
                val adjustedTroops = value.coerceIn(0, maxTroops)
                val delta = adjustedTroops - draftedTroops
                if (delta != 0) {
                    submitAction(
                        GameAction.AdjustDraftTroops(
                            actionIndex = GameLogic.nextActionIndex(sessionState.actions),
                            country = selectedCountry,
                            numberTroops = delta,
                        )
                    )
                } else {
                    publishState()
                }
                return
            }

            uiState = uiState.copy(troopSliderValue = value)
            publishState()
            return
        }

        uiState = uiState.copy(troopSliderValue = value)
        publishState()
    }

    fun showDefaultDraftSlider() {
        val sessionState = state.value
        if (!sessionState.inputEnabled || sessionState.currentState.phase != TurnPhase.Draft) {
            return
        }

        uiState = uiState.copy(
            selectedCountry = null,
            targetCountry = null,
        )
        publishState()
    }

    fun submitFortify() {
        val sessionState = state.value
        if (!hasPendingFortify(sessionState)) {
            return
        }
        submitPendingFortify(sessionState) {
            submitAction(GameAction.EndTurn(GameLogic.nextActionIndex(state.value.actions))) {
                uiState = UiState()
                publishState()
            }
        }
    }

    fun cancelFortify() {
        val sessionState = state.value
        if (!sessionState.inputEnabled || sessionState.currentState.phase != TurnPhase.Fortify) {
            return
        }

        if (hasPendingFortify(sessionState)) {
            submitAction(GameAction.CancelFortify(GameLogic.nextActionIndex(sessionState.actions)))
        }
        clearSelection()
    }

    fun startReplay() {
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

    fun showLatest(markViewed: Boolean) {
        showThrough(latestActionIndex)
        if (markViewed) {
            markViewed(latestActionIndex)
        }
        if (replayState !is ReplayState.Replaying) {
            replayState = ReplayState.Idle
        }
        publishState()
    }

    fun markViewed(actionIndex: Int) {
        lastViewedStep = maxOf(lastViewedStep, actionIndex)
    }

    fun dispose() {
        replayJob?.cancel()
        replayJob = null
        listeners.clear()
    }

    fun hasUnseenActions(): Boolean =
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
        uiState = UiState()
        publishState()
    }

    private fun clearSelection() {
        uiState = uiState.copy(
            selectedCountry = null,
            targetCountry = null,
        )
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
            uiState = uiState,
            troopSlider = troopSliderFor(currentState),
            replayState = replayState,
            isActionPending = isActionPending,
        )
    }

    private fun publishState() {
        val updatedState = buildState()
        _state.value = updatedState
        listeners.forEach { it(updatedState) }
    }

    private fun submitAction(
        action: GameAction,
        onSuccess: (GameAction?) -> Unit = {},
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

    private fun handleActionResult(resolvedAction: GameAction?) {
        val action = resolvedAction ?: visibleSteps.lastOrNull()?.action
        if (action is GameAction.AttackCountry && action.conquered) {
            uiState = uiState.copy(
                selectedCountry = action.defenderCountry,
                targetCountry = null,
                troopSliderValue = action.movedTroops,
            )
            publishState()
        }
    }

    private fun troopSliderFor(
        currentState: GameView,
    ): ClientTroopSlider? {
        val sessionState = PlayerSessionUiState(
            playerId = playerId,
            gameView = currentView,
            currentState = currentState,
            steps = visibleSteps,
            isActive = isActive,
            mode = if (currentState.playerId == playerId) ClientMode.Playing else ClientMode.Watching(currentState.playerId),
            uiState = uiState,
            troopSlider = null,
            replayState = replayState,
        )
        val conqueredAttack = latestConqueredAttack(sessionState)
        if (conqueredAttack != null) {
            val maxTroops = conqueredAttack.attackerTroops - conqueredAttack.attackerLosses - 1
            if (maxTroops >= 1) {
                val latestMove = latestConqueredTroopMove(conqueredAttack)
                return ClientTroopSlider(
                    label = "Move troops",
                    min = 1,
                    max = maxTroops,
                    value = (latestMove?.movedTroops ?: conqueredAttack.movedTroops).coerceIn(1, maxTroops),
                )
            }
        }

        if (currentState.phase == TurnPhase.Draft) {
            val selectedCountry = uiState.selectedCountry
            if (selectedCountry != null && currentState.map[selectedCountry]?.ownerId == currentState.playerId) {
                val draftedTroops = GameLogic.currentDraftTroopsByCountry(
                    actions = visibleSteps.map(GameViewStep::action),
                    currentState = currentState,
                )[selectedCountry] ?: 0
                val maxTroops = draftedTroops + currentState.resources
                if (maxTroops > 0) {
                    return ClientTroopSlider(
                        label = "Draft on ${countryLabel(selectedCountry)}",
                        min = 0,
                        max = maxTroops,
                        value = draftedTroops.coerceIn(0, maxTroops),
                        defaultClickValue = uiState.troopSliderValue,
                    )
                }
            }

            if (currentState.resources <= 0) {
                return null
            }
            return ClientTroopSlider(
                label = "Draft troops",
                min = 1,
                max = currentState.resources,
                value = uiState.troopSliderValue.coerceIn(1, currentState.resources),
            )
        }

        if (currentState.phase == TurnPhase.Fortify) {
            val selectedCountry = uiState.selectedCountry ?: return null
            val selectedCountryState = currentState.map[selectedCountry] ?: return null
            if (selectedCountryState.ownerId == currentState.playerId && selectedCountryState.troopCount > 1) {
                val maxTroops = selectedCountryState.troopCount - 1
                val targetCountry = uiState.targetCountry
                return ClientTroopSlider(
                    label = if (targetCountry == null) {
                        "Fortify from ${countryLabel(selectedCountry)}"
                    } else {
                        "Fortify ${countryLabel(selectedCountry)} to ${countryLabel(targetCountry)}"
                    },
                    min = 1,
                    max = maxTroops,
                    value = uiState.troopSliderValue.coerceIn(1, maxTroops),
                    primaryActionLabel = targetCountry?.let { "Fortify" },
                    secondaryActionLabel = "Cancel fortify",
                )
            }
        }

        return null
    }

    private fun submitPendingFortify(
        sessionState: PlayerSessionUiState,
        onSuccess: (GameAction?) -> Unit = {},
    ): Boolean {
        if (!sessionState.inputEnabled || sessionState.currentState.phase != TurnPhase.Fortify) {
            return false
        }
        val pendingTarget = pendingFortifyTarget(sessionState) ?: return false
        val selectedCountryState = sessionState.currentState.map[pendingTarget.first] ?: return false
        val maxTroops = selectedCountryState.troopCount - 1
        if (maxTroops < 1) {
            return false
        }
        submitAction(
            GameAction.FortifyCountry(
                actionIndex = GameLogic.nextActionIndex(sessionState.actions),
                sourceCountry = pendingTarget.first,
                targetCountry = pendingTarget.second,
                numberTroops = uiState.troopSliderValue.coerceIn(1, maxTroops),
            ),
            onSuccess = onSuccess,
        )
        return true
    }

    private fun countryLabel(countryId: String): String =
        mapConfig.countries.firstOrNull { it.id == countryId }?.name ?: countryId.replace('_', ' ')

    private fun hasPendingFortify(sessionState: PlayerSessionUiState): Boolean =
        pendingFortifyTarget(sessionState) != null

    private fun pendingFortifyTarget(sessionState: PlayerSessionUiState): Pair<String, String>? =
        if (uiState.selectedCountry != null && uiState.targetCountry != null) {
            uiState.selectedCountry!! to uiState.targetCountry!!
        } else {
            GameLogic.pendingFortifyTarget(sessionState.actions)
        }

    private fun latestConqueredAttack(sessionState: PlayerSessionUiState): GameAction.AttackCountry? {
        val latestAttack = sessionState.actions
            .filterIsInstance<GameAction.AttackCountry>()
            .lastOrNull()
        return latestAttack
            ?.takeIf { it.conquered }
            ?.takeIf { sessionState.currentState.phase == TurnPhase.Attack }
            ?.takeIf { sessionState.uiState.selectedCountry == it.defenderCountry }
    }

    private fun latestConqueredTroopMove(
        attack: GameAction.AttackCountry,
    ): GameAction.AdjustAttackMove? = visibleSteps
        .map(GameViewStep::action)
        .filterIsInstance<GameAction.AdjustAttackMove>()
        .lastOrNull { action ->
            action.attackerCountry == attack.attackerCountry &&
                action.defenderCountry == attack.defenderCountry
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
        val nextPlayerType = nextStep.view.playerById[nextStep.action.playerId]?.playerType
        val delayDuration = if (nextPlayerType == PlayerType.AI) {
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

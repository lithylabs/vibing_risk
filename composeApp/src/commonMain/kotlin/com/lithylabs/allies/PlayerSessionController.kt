package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import com.lithylabs.allies.shared.ui.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.Duration.Companion.milliseconds

class PlayerSessionController(
    val playerId: Int,
    initialView: GameView,
    initialSteps: List<GameViewStep>,
    private val scope: CoroutineScope,
    private val mapConfig: MapConfig,
) : UpdateListener {

    interface Coordinator {
        val requiresReadyHandoff: Boolean
        fun submitAction(action: GameAction): GameActionResult
        fun clearHandoff()
    }

    private var coordinator: Coordinator? = null
    private var visibleSteps = initialSteps
    private var latestSteps = initialSteps
    private var visualUpdatesPaused = false
    private var uiState = UiState()
    private var replayState: ReplayState = ReplayState.Idle
    private var replayJob: Job? = null
    private var handoffState: HandoffState? = null
    private val listeners = mutableSetOf<(PlayerSessionUiState) -> Unit>()
    var lastViewedStep: Int = initialSteps.lastOrNull()?.action?.actionIndex ?: -1
        private set

    private var currentView: GameView = initialSteps.lastOrNull()?.view ?: initialView

    private val _state = MutableStateFlow(buildState())
    val state: StateFlow<PlayerSessionUiState> = _state.asStateFlow()

    val visibleActionIndex: Int
        get() = visibleSteps.lastOrNull()?.action?.actionIndex ?: -1
    val latestActionIndex: Int
        get() = latestSteps.lastOrNull()?.action?.actionIndex ?: -1
    val latestCurrentPlayerId: Int
        get() = latestSteps.lastOrNull()?.view?.currentPlayerId ?: currentView.currentPlayerId

    fun bindCoordinator(coordinator: Coordinator) {
        this.coordinator = coordinator
        updateReplayState()
        publishState()
    }

    fun addStateListener(listener: (PlayerSessionUiState) -> Unit): () -> Unit {
        listeners += listener
        listener(state.value)
        return { listeners -= listener }
    }

    fun activate() {
        uiState = UiState()
        replayJob?.cancel()
        updateReplayState()
        publishState()
        maybeAutoStartReplay()
    }

    fun setHandoffState(handoffState: HandoffState?) {
        this.handoffState = handoffState?.takeIf { it.playerId == playerId }
        updateReplayState()
        publishState()
        maybeAutoStartReplay()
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
            handleActionResult(submitAction(action))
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
                if (hasPendingFortify(sessionState) && !commitPendingFortify(sessionState)) {
                    return
                }
                GameAction.EndTurn(GameLogic.nextActionIndex(state.value.actions))
            }
        }
        if (submitAction(action) is GameActionResult.Accepted) {
            uiState = UiState()
            publishState()
        }
    }

    fun tradeCards(cards: List<RiskCard>) {
        val sessionState = state.value
        if (!sessionState.inputEnabled) {
            return
        }

        if (submitAction(
                GameAction.TradeCards(
                    actionIndex = GameLogic.nextActionIndex(sessionState.actions),
                    cardIds = cards.map { it.id },
                )
            ) is GameActionResult.Accepted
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
                GameAction.MoveConqueredTroops(
                    actionIndex = GameLogic.nextActionIndex(sessionState.actions),
                    attackActionIndex = latestAttack.actionIndex,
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
        if (!commitPendingFortify(sessionState)) {
            return
        }
        if (submitAction(GameAction.EndTurn(GameLogic.nextActionIndex(state.value.actions))) is GameActionResult.Accepted) {
            uiState = UiState()
            publishState()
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

        val firstActionIndex = advanceVisibleAction()
        if (firstActionIndex == null) {
            replayState = ReplayState.Idle
            coordinator?.clearHandoff()
            publishState()
            return
        }
        replayState = ReplayState.Replaying(
            currentActionIndex = firstActionIndex,
            toActionIndex = latestActionIndex,
        )
        publishState()

        replayJob = scope.launch {
            while (hasUnseenActions()) {
                delay(REPLAY_ACTION_DELAY)
                val nextActionIndex = advanceVisibleAction() ?: break
                replayState = ReplayState.Replaying(
                    currentActionIndex = nextActionIndex,
                    toActionIndex = latestActionIndex,
                )
                publishState()
            }
            markViewed(visibleActionIndex)
            replayState = ReplayState.Idle
            handoffState = null
            coordinator?.clearHandoff()
            publishState()
        }
    }

    fun pauseVisualUpdates() {
        visualUpdatesPaused = true
    }

    fun resumeVisualUpdates() {
        visualUpdatesPaused = false
    }

    fun showLatest(markViewed: Boolean) {
        if (visualUpdatesPaused) return

        showThrough(latestActionIndex)
        if (markViewed) {
            markViewed(latestActionIndex)
        }
        updateReplayState()
        publishState()
        maybeAutoStartReplay()
    }

    fun markViewed(actionIndex: Int) {
        lastViewedStep = maxOf(lastViewedStep, actionIndex)
    }

    fun hasUnseenActions(): Boolean =
        visibleActionIndex < latestActionIndex

    fun advanceVisibleAction(): Int? {
        if (!hasUnseenActions()) {
            return null
        }

        val nextActionIndex = visibleActionIndex + 1
        showThrough(nextActionIndex)
        publishState()
        return nextActionIndex
    }

    override fun receive(message: UpdateMessage) {
        val update = (message as? GameUpdateMessage)?.update ?: return
        if (update.playerId != playerId || update.steps.isEmpty()) {
            return
        }
        latestSteps = latestSteps + update.steps
        updateReplayState()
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
            mode = if (currentState.playerId == playerId) ClientMode.Playing else ClientMode.Watching(currentState.playerId),
            uiState = uiState,
            troopSlider = troopSliderFor(currentState),
            replayState = replayState,
        )
    }

    private fun publishState() {
        val updatedState = buildState()
        _state.value = updatedState
        listeners.forEach { it(updatedState) }
    }

    private fun submitAction(action: GameAction): GameActionResult {
        val coordinator = coordinator ?: error("PlayerSessionController coordinator is not bound")
        val result = coordinator.submitAction(action)
        if (replayState !is ReplayState.Replaying) {
            updateReplayState()
        }
        publishState()
        maybeAutoStartReplay()
        return result
    }

    private fun handleActionResult(result: GameActionResult) {
        if (result !is GameActionResult.Accepted) {
            return
        }

        val resolvedAction = result.resolvedAction ?: visibleSteps.lastOrNull()?.action
        if (resolvedAction is GameAction.AttackCountry && resolvedAction.conquered) {
            uiState = uiState.copy(
                selectedCountry = resolvedAction.defenderCountry,
                targetCountry = null,
                troopSliderValue = resolvedAction.movedTroops,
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

    private fun commitPendingFortify(sessionState: PlayerSessionUiState): Boolean {
        if (!sessionState.inputEnabled || sessionState.currentState.phase != TurnPhase.Fortify) {
            return false
        }
        val pendingTarget = pendingFortifyTarget(sessionState) ?: return false
        val selectedCountryState = sessionState.currentState.map[pendingTarget.first] ?: return false
        val maxTroops = selectedCountryState.troopCount - 1
        if (maxTroops < 1) {
            return false
        }
        val result = submitAction(
            GameAction.FortifyCountry(
                actionIndex = GameLogic.nextActionIndex(sessionState.actions),
                sourceCountry = pendingTarget.first,
                targetCountry = pendingTarget.second,
                numberTroops = uiState.troopSliderValue.coerceIn(1, maxTroops),
            )
        )
        return result is GameActionResult.Accepted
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
    ): GameAction.MoveConqueredTroops? = visibleSteps
        .map(GameViewStep::action)
        .filterIsInstance<GameAction.MoveConqueredTroops>()
        .lastOrNull { it.attackActionIndex == attack.actionIndex }

    private fun showThrough(actionIndex: Int) {
        val nextVisibleSteps = latestSteps.filter { step -> step.action.actionIndex <= actionIndex }
        currentView = if (actionIndex >= latestActionIndex) {
            latestSteps.lastOrNull()?.view ?: currentView
        } else {
            nextVisibleSteps.lastOrNull()?.view ?: currentView
        }
        visibleSteps = nextVisibleSteps
    }

    private fun updateReplayState() {
        replayState = when {
            replayState is ReplayState.Replaying -> replayState
            handoffState != null -> ReplayState.Ready(
                playerId = handoffState!!.playerId,
                fromActionIndex = handoffState!!.fromActionIndex,
                toActionIndex = handoffState!!.toActionIndex,
            )
            visibleActionIndex < latestActionIndex -> ReplayState.Ready(
                playerId = playerId,
                fromActionIndex = visibleActionIndex + 1,
                toActionIndex = latestActionIndex,
            )
            else -> ReplayState.Idle
        }
    }

    private fun maybeAutoStartReplay() {
        val coordinator = coordinator ?: return
        if (!coordinator.requiresReadyHandoff && replayState is ReplayState.Ready) {
            startReplay()
        }
    }

    private companion object {
        val REPLAY_ACTION_DELAY = 650.milliseconds
    }
}

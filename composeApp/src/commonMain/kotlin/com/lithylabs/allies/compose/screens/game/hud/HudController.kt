package com.lithylabs.allies.compose.screens.game.hud

import androidx.lifecycle.*
import com.lithylabs.allies.compose.screens.game.*
import com.lithylabs.allies.compose.screens.game.map.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.ui.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class HudController(
    private var sessionController: PlayerSessionController,
    private val mapController: MapController,
    private val mapConfig: MapConfig,
) : ViewModel() {
    private var isActionListMinimized = false
    private var notificationMessage: String? = null
    private val _state = MutableStateFlow(buildHudState())
    val state: StateFlow<HudUiState> = _state.asStateFlow()
    private var unsubscribeMap = mapController.addStateListener { refreshHudState() }
    private var sessionStateJob = observeSession(sessionController)

    fun endPhase() {
        val sessionState = sessionController.state.value
        if (!sessionState.inputEnabled) {
            return
        }

        val actionIndex = sessionState.latestActionIndex + 1
        val action = when (sessionState.displayedView.phase) {
            TurnPhase.Draft -> GameAction.EndDraft(actionIndex)
            TurnPhase.Attack -> GameAction.EndAttack(actionIndex)
            TurnPhase.Fortify -> {
                if (mapController.pendingFortifyTarget(sessionState) != null) {
                    submitPendingFortify(sessionState, actionIndex)
                    sessionController.submitAction(GameAction.EndTurn(actionIndex + 1))
                    mapController.reset()
                    return
                }
                GameAction.EndTurn(sessionController.state.value.latestActionIndex + 1)
            }
        }
        sessionController.submitAction(action)
        mapController.reset()
    }

    fun tradeCards(cards: List<RiskCard>) {
        val sessionState = sessionController.state.value
        if (!sessionState.inputEnabled) {
            return
        }

        sessionController.submitAction(
            GameAction.TradeCards(
                actionIndex = sessionState.latestActionIndex + 1,
                cardIds = cards.map { it.id },
            )
        )
        mapController.setTroopSliderValue(1)
    }

    fun changeTroopSlider(value: Int) {
        val sessionState = sessionController.state.value
        if (!sessionState.inputEnabled) {
            return
        }

        val latestAttack = latestConqueredAttack(sessionState)
        if (latestAttack != null) {
            val movableTroops = latestAttack.attackerTroops - latestAttack.attackerLosses
            mapController.setTroopSliderValue(value.coerceIn(1, movableTroops - 1))
            return
        }

        if (sessionState.displayedView.phase == TurnPhase.Draft) {
            val selectedCountry = mapController.mapStateValue.selectedCountry
            if (selectedCountry != null &&
                sessionState.displayedView.map[selectedCountry]?.ownerId == sessionState.displayedView.playerId
            ) {
                val draftedTroops = UiLogic.currentDraftTroopsByCountry(
                    actions = displayedActions(sessionState),
                    currentState = sessionState.displayedView,
                )[selectedCountry] ?: 0
                val maxTroops = draftedTroops + sessionState.displayedView.resources
                val adjustedTroops = value.coerceIn(0, maxTroops)
                val delta = adjustedTroops - draftedTroops
                if (delta != 0) {
                    sessionController.submitAction(
                        GameAction.AdjustDraftTroops(
                            actionIndex = sessionState.latestActionIndex + 1,
                            country = selectedCountry,
                            numberTroops = delta,
                        )
                    )
                } else {
                    refreshHudState()
                }
                return
            }

            mapController.setTroopSliderValue(value)
            return
        }

        mapController.setTroopSliderValue(value)
    }

    fun attackSelectedTarget() {
        val sessionState = sessionController.state.value
        if (!sessionState.inputEnabled || sessionState.displayedView.phase != TurnPhase.Attack) {
            return
        }
        val mapState = mapController.mapStateValue
        val attackerCountry = mapState.selectedCountry ?: return
        val defenderCountry = mapState.targetCountry ?: return
        sessionController.submitAction(
            GameAction.AttackCountry(
                actionIndex = sessionState.latestActionIndex + 1,
                attackerCountry = attackerCountry,
                defenderCountry = defenderCountry,
            )
        )
    }

    fun submitAttackMove() {
        val sessionState = sessionController.state.value
        if (!sessionState.inputEnabled || sessionState.displayedView.phase != TurnPhase.Attack) {
            return
        }
        val latestAttack = latestConqueredAttack(sessionState) ?: return
        val movableTroops = latestAttack.attackerTroops - latestAttack.attackerLosses
        if (movableTroops <= 1) {
            return
        }
        val movedTroops = mapController.mapStateValue.troopSliderValue.coerceIn(1, movableTroops - 1)
        val latestMove = latestConqueredTroopMove(sessionState, latestAttack)
        val currentMovedTroops = latestMove?.movedTroops ?: latestAttack.movedTroops
        if (movedTroops == currentMovedTroops) {
            return
        }
        sessionController.submitAction(
            GameAction.AdjustAttackMove(
                actionIndex = sessionState.latestActionIndex + 1,
                attackerCountry = latestAttack.attackerCountry,
                defenderCountry = latestAttack.defenderCountry,
                remainingTroops = movableTroops - movedTroops,
                movedTroops = movedTroops,
            )
        )
    }

    fun submitAttackMove(
        attackerCountry: String,
        defenderCountry: String,
        movableTroops: Int,
    ) {
        val sessionState = sessionController.state.value
        if (!sessionState.inputEnabled || movableTroops <= 1) {
            return
        }
        val movedTroops = mapController.mapStateValue.troopSliderValue.coerceIn(1, movableTroops - 1)
        val latestMove = displayedActions(sessionState)
            .filterIsInstance<GameAction.AdjustAttackMove>()
            .lastOrNull { action ->
                action.attackerCountry == attackerCountry &&
                    action.defenderCountry == defenderCountry
            }
        val latestAttack = displayedActions(sessionState)
            .filterIsInstance<GameAction.AttackCountry>()
            .lastOrNull { action ->
                action.conquered &&
                    action.attackerCountry == attackerCountry &&
                    action.defenderCountry == defenderCountry
            }
        val currentMovedTroops = latestMove?.movedTroops ?: latestAttack?.movedTroops
        if (movedTroops == currentMovedTroops) {
            return
        }
        sessionController.submitAction(
            GameAction.AdjustAttackMove(
                actionIndex = sessionState.latestActionIndex + 1,
                attackerCountry = attackerCountry,
                defenderCountry = defenderCountry,
                remainingTroops = movableTroops - movedTroops,
                movedTroops = movedTroops,
            )
        )
    }

    fun submitFortify() {
        val sessionState = sessionController.state.value
        if (mapController.pendingFortifyTarget(sessionState) == null) {
            return
        }
        val actionIndex = sessionState.latestActionIndex + 1
        submitPendingFortify(sessionState, actionIndex)
        sessionController.submitAction(GameAction.EndTurn(actionIndex + 1))
        mapController.reset()
    }

    fun cancelFortify() {
        val sessionState = sessionController.state.value
        if (!sessionState.inputEnabled || sessionState.displayedView.phase != TurnPhase.Fortify) {
            return
        }

        if (mapController.pendingFortifyTarget(sessionState) != null) {
            sessionController.submitAction(GameAction.CancelFortify(sessionState.latestActionIndex + 1))
        }
        mapController.clearSelection()
    }

    fun dismissNotification() {
        notificationMessage = null
        refreshHudState()
    }

    fun attachSession(sessionController: PlayerSessionController) {
        if (this.sessionController === sessionController) {
            return
        }
        sessionStateJob.cancel()
        this.sessionController = sessionController
        sessionStateJob = observeSession(sessionController)
        refreshHudState(sessionController.state.value)
    }

    fun dispose() {
        sessionStateJob.cancel()
        unsubscribeMap()
    }

    override fun onCleared() {
        dispose()
    }

    private fun refreshHudState(sessionState: PlayerSessionUiState = sessionController.state.value) {
        _state.value = buildHudState(sessionState)
    }

    private fun observeSession(sessionController: PlayerSessionController): Job =
        viewModelScope.launch(context = Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
            sessionController.state.collect { sessionState ->
                refreshHudState(sessionState)
            }
        }

    private fun buildHudState(sessionState: PlayerSessionUiState = sessionController.state.value): HudUiState =
        HudUiState(
            switchOverlayState = switchOverlayStateFor(sessionState),
            troopSlider = troopSliderFor(sessionState),
            combatOverlay = combatOverlayFor(sessionState),
            notificationMessage = notificationMessage,
            isActionListMinimized = isActionListMinimized,
        )

    private fun switchOverlayStateFor(sessionState: PlayerSessionUiState): SwitchOverlayState? =
        when (val replayState = sessionState.replayState) {
            is ReplayState.Ready -> SwitchOverlayState.Ready(replayState.playerId)
            else -> null
        }

    private fun combatOverlayFor(sessionState: PlayerSessionUiState): CombatOverlayState? {
        val currentState = sessionState.displayedView
        if (currentState.phase != TurnPhase.Attack) {
            return null
        }

        val latestAction = displayedActions(sessionState).lastOrNull()
        if (latestAction is GameAction.AttackCountry) {
            return CombatOverlayState.Result(
                attackerCountryName = countryLabel(latestAction.attackerCountry),
                defenderCountryName = countryLabel(latestAction.defenderCountry),
                attackerPlayerId = latestAction.playerId,
                defenderPlayerId = latestAction.defenderOwnerId,
                attackerWon = latestAction.conquered,
                percentWin = latestAction.winProbability * 100.0,
                attackerLosses = latestAction.attackerLosses,
                defenderLosses = latestAction.defenderLosses,
            )
        }

        val mapState = mapController.mapStateValue
        val attackerCountry = mapState.selectedCountry ?: return null
        val defenderCountry = mapState.targetCountry ?: return null
        val attackerState = currentState.map[attackerCountry] ?: return null
        val defenderState = currentState.map[defenderCountry] ?: return null
        if (attackerState.ownerId != currentState.playerId || defenderState.ownerId == currentState.playerId) {
            return null
        }
        val attackerTotal = attackerState.troopCount - 1
        if (attackerTotal < 1 || defenderState.troopCount < 1) {
            return null
        }

        val odds = CombatHandler.getOdds(
            attackerTotal = attackerTotal,
            defenderTotal = defenderState.troopCount,
        )
        return CombatOverlayState.Odds(
            attackerCountryName = countryLabel(attackerCountry),
            defenderCountryName = countryLabel(defenderCountry),
            percentWin = odds.percentWin,
        )
    }

    private fun troopSliderFor(sessionState: PlayerSessionUiState): ClientTroopSlider? {
        val currentState = sessionState.displayedView
        val mapState = mapController.mapStateValue
        val conqueredAttack = latestConqueredAttack(sessionState)
        if (conqueredAttack != null) {
            val maxTroops = conqueredAttack.attackerTroops - conqueredAttack.attackerLosses - 1
            if (maxTroops >= 1) {
                val latestMove = latestConqueredTroopMove(sessionState, conqueredAttack)
                return ClientTroopSlider(
                    label = "Move troops",
                    min = 1,
                    max = maxTroops,
                    value = (latestMove?.movedTroops ?: mapState.troopSliderValue).coerceIn(1, maxTroops),
                )
            }
        }

        if (currentState.phase == TurnPhase.Draft) {
            val selectedCountry = mapState.selectedCountry
            if (selectedCountry != null && currentState.map[selectedCountry]?.ownerId == currentState.playerId) {
                val draftedTroops = UiLogic.currentDraftTroopsByCountry(
                    actions = displayedActions(sessionState),
                    currentState = currentState,
                )[selectedCountry] ?: 0
                val maxTroops = draftedTroops + currentState.resources
                if (maxTroops > 0) {
                    return ClientTroopSlider(
                        label = "Draft on ${countryLabel(selectedCountry)}",
                        min = 0,
                        max = maxTroops,
                        value = draftedTroops.coerceIn(0, maxTroops),
                        defaultClickValue = mapState.troopSliderValue,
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
                value = mapState.troopSliderValue.coerceIn(1, currentState.resources),
            )
        }

        if (currentState.phase == TurnPhase.Fortify) {
            val selectedCountry = mapState.selectedCountry ?: return null
            val selectedCountryState = currentState.map[selectedCountry] ?: return null
            if (selectedCountryState.ownerId == currentState.playerId && selectedCountryState.troopCount > 1) {
                val maxTroops = selectedCountryState.troopCount - 1
                val targetCountry = mapState.targetCountry
                return ClientTroopSlider(
                    label = if (targetCountry == null) {
                        "Fortify from ${countryLabel(selectedCountry)}"
                    } else {
                        "Fortify ${countryLabel(selectedCountry)} to ${countryLabel(targetCountry)}"
                    },
                    min = 1,
                    max = maxTroops,
                    value = mapState.troopSliderValue.coerceIn(1, maxTroops),
                    primaryActionLabel = targetCountry?.let { "Fortify" },
                    secondaryActionLabel = "Cancel fortify",
                )
            }
        }

        return null
    }

    private fun submitPendingFortify(
        sessionState: PlayerSessionUiState,
        actionIndex: Int = sessionState.latestActionIndex + 1,
    ): Boolean {
        if (!sessionState.inputEnabled || sessionState.displayedView.phase != TurnPhase.Fortify) {
            return false
        }
        val pendingTarget = mapController.pendingFortifyTarget(sessionState) ?: return false
        val selectedCountryState = sessionState.displayedView.map[pendingTarget.first] ?: return false
        val maxTroops = selectedCountryState.troopCount - 1
        if (maxTroops < 1) {
            return false
        }
        sessionController.submitAction(
            GameAction.FortifyCountry(
                actionIndex = actionIndex,
                sourceCountry = pendingTarget.first,
                targetCountry = pendingTarget.second,
                numberTroops = mapController.mapStateValue.troopSliderValue.coerceIn(1, maxTroops),
            )
        )
        return true
    }

    private fun countryLabel(countryId: String): String =
        mapConfig.countries.firstOrNull { it.id == countryId }?.name ?: countryId.replace('_', ' ')

    private fun latestConqueredAttack(sessionState: PlayerSessionUiState): GameAction.AttackCountry? {
        val latestAttack = displayedActions(sessionState)
            .filterIsInstance<GameAction.AttackCountry>()
            .lastOrNull()
        return latestAttack
            ?.takeIf { it.conquered }
            ?.takeIf { !it.resumedDraft }
            ?.takeIf { sessionState.displayedView.phase == TurnPhase.Attack }
            ?.takeIf { mapController.mapStateValue.selectedCountry == it.defenderCountry }
    }

    private fun latestConqueredTroopMove(
        sessionState: PlayerSessionUiState,
        attack: GameAction.AttackCountry,
    ): GameAction.AdjustAttackMove? = displayedActions(sessionState)
        .filterIsInstance<GameAction.AdjustAttackMove>()
        .lastOrNull { action ->
            action.attackerCountry == attack.attackerCountry &&
                action.defenderCountry == attack.defenderCountry
        }

    private fun displayedActions(sessionState: PlayerSessionUiState): List<GameAction> =
        sessionState.allActionsReference
            .filter { action -> action.actionIndex <= sessionState.displayedActionIndex }
}

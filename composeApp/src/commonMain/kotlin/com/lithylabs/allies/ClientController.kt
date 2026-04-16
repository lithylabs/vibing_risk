package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class ClientController(
    private val actions: StateFlow<List<GameAction>>,
    scope: CoroutineScope,
    private val submitActionToHost: (GameAction) -> GameActionResult,
    private val mapConfig: MapConfig,
    val playerId: Int,
) {
    private var uiState = UiState()
    private val _state = MutableStateFlow(actions.value.toClientState())
    val state: StateFlow<ClientState> = _state.asStateFlow()

    init {
        scope.launch {
            actions.collect {
                refreshState()
            }
        }
    }

    fun clickCountry(countryId: String, isDoubleClick: Boolean) {
        val clientState = state.value
        if (!clientState.inputEnabled) {
            return
        }

        if (clientState.currentState.phase == TurnPhase.Fortify && hasPendingFortify(clientState)) {
            return
        }

        val result = UiLogic.clickCountry(
            uiState = uiState,
            currentState = clientState.currentState,
            mapConfig = mapConfig,
            country = countryId,
            actionIndex = GameLogic.nextActionIndex(clientState.actions),
            isDoubleClick = isDoubleClick,
        )
        if (result.action == null && result.uiState == uiState) {
            clearSelection()
            return
        }

        uiState = result.uiState
        refreshState()

        result.action?.let { action ->
            handleActionResult(submitAction(action))
        }
    }

    fun clickEmptyMap() {
        val clientState = state.value
        if (!clientState.inputEnabled) {
            return
        }

        if (clientState.currentState.phase == TurnPhase.Fortify && hasPendingFortify(clientState)) {
            return
        }
        clearSelection()
    }

    private fun clearSelection() {
        uiState = uiState.copy(
            selectedCountry = null,
            targetCountry = null,
        )
        refreshState()
    }

    fun endPhase() {
        val clientState = state.value
        if (!clientState.inputEnabled) {
            return
        }

        val actionIndex = GameLogic.nextActionIndex(clientState.actions)
        val action = when (clientState.currentState.phase) {
            TurnPhase.Draft -> GameAction.EndDraft(actionIndex)
            TurnPhase.Attack -> GameAction.EndAttack(actionIndex)
            TurnPhase.Fortify -> {
                if (hasPendingFortify(clientState) && !commitPendingFortify(clientState)) {
                    return
                }
                GameAction.EndTurn(GameLogic.nextActionIndex(state.value.actions))
            }
        }
        if (submitAction(action) is GameActionResult.Accepted) {
            uiState = UiState()
            refreshState()
        }
    }

    fun tradeCards(cards: List<RiskCard>) {
        val clientState = state.value
        if (!clientState.inputEnabled) {
            return
        }

        if (submitAction(
                GameAction.TradeCards(
                    actionIndex = GameLogic.nextActionIndex(clientState.actions),
                    cardIds = cards.map { it.id },
                )
            ) is GameActionResult.Accepted
        ) {
            uiState = uiState.copy(troopSliderValue = 1)
            refreshState()
        }
    }

    fun changeTroopSlider(value: Int) {
        val clientState = state.value
        if (!clientState.inputEnabled) {
            return
        }

        val latestAttack = latestConqueredAttack(clientState)
        if (latestAttack != null) {
            val movableTroops = latestAttack.attackerTroops - latestAttack.attackerLosses
            val movedTroops = value.coerceIn(1, movableTroops - 1)
            submitAction(
                GameAction.MoveConqueredTroops(
                    actionIndex = GameLogic.nextActionIndex(clientState.actions),
                    attackActionIndex = latestAttack.actionIndex,
                    remainingTroops = movableTroops - movedTroops,
                    movedTroops = movedTroops,
                )
            )
        }

        if (clientState.currentState.phase == TurnPhase.Draft) {
            val selectedCountry = uiState.selectedCountry
            if (selectedCountry != null && clientState.currentState.map[selectedCountry]?.ownerId == clientState.currentState.playerId) {
                val draftedTroops = GameLogic.currentDraftTroopsByCountry(
                    actions = clientState.actions,
                    currentState = clientState.currentState,
                )[selectedCountry] ?: 0
                val maxTroops = draftedTroops + clientState.currentState.resources
                val adjustedTroops = value.coerceIn(0, maxTroops)
                val delta = adjustedTroops - draftedTroops
                if (delta != 0) {
                    submitAction(
                        GameAction.AdjustDraftTroops(
                            actionIndex = GameLogic.nextActionIndex(clientState.actions),
                            country = selectedCountry,
                            numberTroops = delta,
                        )
                    )
                } else {
                    refreshState()
                }
                return
            }

            uiState = uiState.copy(troopSliderValue = value)
            refreshState()
            return
        }

        uiState = uiState.copy(troopSliderValue = value)
        refreshState()
    }

    fun showDefaultDraftSlider() {
        val clientState = state.value
        if (!clientState.inputEnabled || clientState.currentState.phase != TurnPhase.Draft) {
            return
        }

        uiState = uiState.copy(
            selectedCountry = null,
            targetCountry = null,
        )
        refreshState()
    }

    fun submitFortify() {
        val clientState = state.value
        if (!commitPendingFortify(clientState)) {
            return
        }
        if (submitAction(GameAction.EndTurn(GameLogic.nextActionIndex(state.value.actions))) is GameActionResult.Accepted) {
            uiState = UiState()
            refreshState()
        }
    }

    private fun commitPendingFortify(clientState: ClientState): Boolean {
        if (!clientState.inputEnabled || clientState.currentState.phase != TurnPhase.Fortify) {
            return false
        }
        val pendingTarget = pendingFortifyTarget(clientState) ?: return false
        val selectedCountry = pendingTarget.first
        val targetCountry = pendingTarget.second
        val selectedCountryState = clientState.currentState.map[selectedCountry] ?: return false
        val maxTroops = selectedCountryState.troopCount - 1
        if (maxTroops < 1) {
            return false
        }
        val result = submitAction(
            GameAction.FortifyCountry(
                actionIndex = GameLogic.nextActionIndex(clientState.actions),
                sourceCountry = selectedCountry,
                targetCountry = targetCountry,
                numberTroops = uiState.troopSliderValue.coerceIn(1, maxTroops),
            )
        )
        return result is GameActionResult.Accepted
    }

    fun cancelFortify() {
        val clientState = state.value
        if (!clientState.inputEnabled || clientState.currentState.phase != TurnPhase.Fortify) {
            return
        }

        if (hasPendingFortify(clientState)) {
            submitAction(GameAction.CancelFortify(GameLogic.nextActionIndex(clientState.actions)))
        }
        clearSelection()
    }

    fun submitAction(action: GameAction): GameActionResult {
        val result = submitActionToHost(action)
        refreshState()
        return result
    }

    private fun handleActionResult(result: GameActionResult) {
        if (result !is GameActionResult.Accepted) {
            return
        }

        val resolvedAction = result.resolvedAction
            ?: actions.value.lastOrNull()
        if (resolvedAction is GameAction.AttackCountry && resolvedAction.conquered) {
            uiState = uiState.copy(
                selectedCountry = resolvedAction.defenderCountry,
                targetCountry = null,
                troopSliderValue = resolvedAction.movedTroops,
            )
            refreshState()
        }
    }

    private fun refreshState() {
        _state.value = actions.value.toClientState()
    }

    private fun List<GameAction>.toClientState(): ClientState {
        val gameState = GameLogic.projectActions(this)
        val currentState = GameLogic.projectCurrentState(gameState)
        return ClientState(
            playerId = playerId,
            gameState = gameState,
            actions = this,
            currentState = currentState,
            mode = modeFor(currentState),
            uiState = uiState,
            troopSlider = troopSliderFor(gameState, currentState),
        )
    }

    private fun modeFor(currentState: GameState): ClientMode =
        if (currentState.playerId == playerId) {
            ClientMode.Playing
        } else {
            ClientMode.Watching(currentState.playerId)
        }

    private fun troopSliderFor(
        gameState: GameState,
        currentState: GameState,
    ): ClientTroopSlider? {
        val conqueredAttack = latestConqueredAttack(
            ClientState(
                playerId = playerId,
                gameState = gameState,
                actions = actions.value,
                currentState = currentState,
                mode = modeFor(currentState),
                uiState = uiState,
                troopSlider = null,
            )
        )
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
                    actions = actions.value,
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

    private fun countryLabel(countryId: String): String =
        mapConfig.countries.firstOrNull { it.id == countryId }?.name ?: countryId.replace('_', ' ')

    private fun hasPendingFortify(clientState: ClientState): Boolean =
        pendingFortifyTarget(clientState) != null

    private fun pendingFortifyTarget(clientState: ClientState): Pair<String, String>? =
        if (uiState.selectedCountry != null && uiState.targetCountry != null) {
            uiState.selectedCountry!! to uiState.targetCountry!!
        } else {
            GameLogic.pendingFortifyTarget(clientState.actions)
        }

    private fun latestConqueredAttack(clientState: ClientState): GameAction.AttackCountry? {
        val latestAttack = clientState.actions
            .filterIsInstance<GameAction.AttackCountry>()
            .lastOrNull()
        return latestAttack
            ?.takeIf { it.conquered }
            ?.takeIf { clientState.currentState.phase == TurnPhase.Attack }
            ?.takeIf { clientState.uiState.selectedCountry == it.defenderCountry }
    }

    private fun latestConqueredTroopMove(
        attack: GameAction.AttackCountry,
    ): GameAction.MoveConqueredTroops? = actions.value
        .filterIsInstance<GameAction.MoveConqueredTroops>()
        .lastOrNull { it.attackActionIndex == attack.actionIndex }
}

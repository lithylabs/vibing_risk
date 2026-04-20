package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.logic.*
import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.view.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.Duration.Companion.milliseconds

class ClientController(
    private val game: Game,
    private val scope: CoroutineScope,
    private val mapConfig: MapConfig,
) {
    private var uiState = UiState()
    private var activeSession = game.activeSession.value
    private var replayState: ReplayState = replayStateFor(activeSession)
    private var actionsJob: Job? = null
    private var replayJob: Job? = null
    val playerId: Int
        get() = activeSession.playerId

    private val _state = MutableStateFlow(toClientState())
    val state: StateFlow<ClientState> = _state.asStateFlow()

    init {
        observeSessionActions(activeSession)
        scope.launch {
            game.activeSession.collect { session ->
                if (session != activeSession) {
                    switchSession(session)
                }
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
        val submittedSession = activeSession
        val result = activeSession.submitAction(action)
        if (game.activeSession.value != activeSession) {
            switchSession(game.activeSession.value)
        } else if (submittedSession == activeSession) {
            replayState = replayStateFor(activeSession)
        }
        refreshState()
        maybeAutoStartReplay()
        return result
    }

    fun startReplay() {
        if (replayState !is ReplayState.Ready || replayJob?.isActive == true) {
            return
        }

        val firstActionIndex = activeSession.advanceVisibleAction()
        if (firstActionIndex == null) {
            replayState = ReplayState.Idle
            game.clearHandoff()
            refreshState()
            return
        }
        replayState = ReplayState.Replaying(
            currentActionIndex = firstActionIndex,
            toActionIndex = activeSession.latestActionIndex,
        )
        refreshState()

        replayJob = scope.launch {
            while (activeSession.hasUnseenActions()) {
                delay(REPLAY_ACTION_DELAY)
                val nextActionIndex = activeSession.advanceVisibleAction() ?: break
                replayState = ReplayState.Replaying(
                    currentActionIndex = nextActionIndex,
                    toActionIndex = activeSession.latestActionIndex,
                )
                refreshState()
            }
            activeSession.markSeen(activeSession.visibleActionIndex)
            replayState = ReplayState.Idle
            game.clearHandoff()
            refreshState()
        }
    }

    private fun handleActionResult(result: GameActionResult) {
        if (result !is GameActionResult.Accepted) {
            return
        }

        val resolvedAction = result.resolvedAction
            ?: activeSession.steps.value.lastOrNull()?.action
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
        _state.value = toClientState()
    }

    private fun toClientState(): ClientState {
        val gameView = activeSession.gameView.value
        val steps = activeSession.steps.value
        val currentState = gameView
        return ClientState(
            playerId = activeSession.playerId,
            gameView = gameView,
            steps = steps,
            currentState = currentState,
            mode = modeFor(currentState),
            uiState = uiState,
            troopSlider = troopSliderFor(gameView, currentState),
            replayState = replayState,
        )
    }

    private fun modeFor(currentState: GameView): ClientMode =
        if (currentState.playerId == playerId) {
            ClientMode.Playing
        } else {
            ClientMode.Watching(currentState.playerId)
        }

    private fun troopSliderFor(
        gameView: GameView,
        currentState: GameView,
    ): ClientTroopSlider? {
        val conqueredAttack = latestConqueredAttack(
            ClientState(
                playerId = activeSession.playerId,
                gameView = gameView,
                steps = activeSession.steps.value,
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
                    actions = activeSession.steps.value.map(GameViewStep::action),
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
    ): GameAction.MoveConqueredTroops? = activeSession.steps.value
        .map(GameViewStep::action)
        .filterIsInstance<GameAction.MoveConqueredTroops>()
        .lastOrNull { it.attackActionIndex == attack.actionIndex }

    private fun switchSession(session: GameSession) {
        activeSession = session
        uiState = UiState()
        replayJob?.cancel()
        val handoffState = game.handoffState.value
        if (handoffState?.playerId == session.playerId) {
            replayState = ReplayState.Ready(
                playerId = handoffState.playerId,
                fromActionIndex = handoffState.fromActionIndex,
                toActionIndex = handoffState.toActionIndex,
            )
        } else {
            replayState = replayStateFor(session)
        }
        observeSessionActions(session)
        refreshState()
    }

    private fun observeSessionActions(session: GameSession) {
        actionsJob?.cancel()
        actionsJob = scope.launch {
            session.steps.collect {
                if (session != activeSession) {
                    return@collect
                }
                if (replayState !is ReplayState.Replaying) {
                    val handoffState = game.handoffState.value
                    if (handoffState?.playerId == session.playerId) {
                        replayState = ReplayState.Ready(
                            playerId = handoffState.playerId,
                            fromActionIndex = handoffState.fromActionIndex,
                            toActionIndex = handoffState.toActionIndex,
                        )
                    } else {
                        replayState = replayStateFor(session)
                    }
                }
                refreshState()
                maybeAutoStartReplay()
            }
        }
    }

    private fun maybeAutoStartReplay() {
        if (!game.requiresReadyHandoff && replayState is ReplayState.Ready) {
            startReplay()
        }
    }

    private fun replayStateFor(session: GameSession): ReplayState {
        val latestActionIndex = session.latestActionIndex
        return if (session.visibleActionIndex < latestActionIndex) {
            ReplayState.Ready(
                playerId = session.playerId,
                fromActionIndex = session.visibleActionIndex + 1,
                toActionIndex = latestActionIndex,
            )
        } else {
            ReplayState.Idle
        }
    }

    private companion object {
        val REPLAY_ACTION_DELAY = 650.milliseconds
    }
}

package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class ClientController(
    private val gameHost: GameHost,
    private val mapConfig: MapConfig,
    val playerId: Int,
) {
    private var uiState = UiState()
    private val _state = MutableStateFlow(gameHost.state.value.toClientState())
    val state: StateFlow<ClientState> = _state.asStateFlow()

    init {
        gameHost.scope.launch {
            gameHost.state.collect {
                refreshState()
            }
        }
    }

    fun clickCountry(countryId: String, isDoubleClick: Boolean) {
        val clientState = state.value
        if (!clientState.inputEnabled) {
            return
        }

        val result = UiLogic.clickCountry(
            uiState = uiState,
            currentState = clientState.currentState,
            mapConfig = mapConfig,
            country = countryId,
            actionIndex = GameLogic.nextActionIndex(clientState.gameState),
            isDoubleClick = isDoubleClick,
        )
        uiState = result.uiState
        refreshState()

        result.action?.let { action ->
            handleActionResult(submitAction(action))
        }
    }

    fun endPhase() {
        val clientState = state.value
        if (!clientState.inputEnabled) {
            return
        }

        val actionIndex = GameLogic.nextActionIndex(clientState.gameState)
        val action = when (clientState.currentState.phase) {
            TurnPhase.Draft -> GameAction.EndDraft(actionIndex)
            TurnPhase.Attack -> GameAction.EndAttack(actionIndex)
            TurnPhase.Fortify -> GameAction.EndTurn(actionIndex)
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
                    actionIndex = GameLogic.nextActionIndex(clientState.gameState),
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
                    actionIndex = GameLogic.nextActionIndex(clientState.gameState),
                    attackActionIndex = latestAttack.actionIndex,
                    remainingTroops = movableTroops - movedTroops,
                    movedTroops = movedTroops,
                )
            )
        }
        uiState = uiState.copy(troopSliderValue = value)
        refreshState()
    }

    fun submitAction(action: GameAction): GameActionResult {
        val result = gameHost.submitAction(action)
        refreshState()
        return result
    }

    private fun handleActionResult(result: GameActionResult) {
        if (result !is GameActionResult.Accepted) {
            return
        }

        val resolvedAction = result.resolvedAction
            ?: result.gameState.turns.lastOrNull()?.actions?.lastOrNull()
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
        _state.value = gameHost.state.value.toClientState()
    }

    private fun GameState.toClientState(): ClientState {
        val currentState = GameLogic.projectCurrentState(this)
        return ClientState(
            playerId = playerId,
            gameState = this,
            currentState = currentState,
            mode = modeFor(currentState),
            uiState = uiState,
            troopSlider = troopSliderFor(this, currentState),
        )
    }

    private fun modeFor(currentState: CurrentState): ClientMode =
        if (currentState.playerId == playerId) {
            ClientMode.Playing
        } else {
            ClientMode.Watching(currentState.playerId)
        }

    private fun troopSliderFor(
        gameState: GameState,
        currentState: CurrentState,
    ): ClientTroopSlider? {
        val conqueredAttack = latestConqueredAttack(
            ClientState(
                playerId = playerId,
                gameState = gameState,
                currentState = currentState,
                mode = modeFor(currentState),
                uiState = uiState,
                troopSlider = null,
            )
        )
        if (conqueredAttack != null) {
            val maxTroops = conqueredAttack.attackerTroops - conqueredAttack.attackerLosses - 1
            if (maxTroops >= 1) {
                val latestMove = latestConqueredTroopMove(gameState, conqueredAttack)
                return ClientTroopSlider(
                    label = "Move troops",
                    min = 1,
                    max = maxTroops,
                    value = (latestMove?.movedTroops ?: conqueredAttack.movedTroops).coerceIn(1, maxTroops),
                )
            }
        }

        if (currentState.phase == TurnPhase.Draft && currentState.resources > 0) {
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
                return ClientTroopSlider(
                    label = "Fortify troops",
                    min = 1,
                    max = maxTroops,
                    value = uiState.troopSliderValue.coerceIn(1, maxTroops),
                )
            }
        }

        return null
    }

    private fun latestConqueredAttack(clientState: ClientState): GameAction.AttackCountry? {
        val latestAttack = clientState.gameState.turns.lastOrNull()?.actions
            ?.filterIsInstance<GameAction.AttackCountry>()
            ?.lastOrNull()
        return latestAttack
            ?.takeIf { it.conquered }
            ?.takeIf { clientState.currentState.phase == TurnPhase.Attack }
            ?.takeIf { clientState.uiState.selectedCountry == it.defenderCountry }
    }

    private fun latestConqueredTroopMove(
        gameState: GameState,
        attack: GameAction.AttackCountry,
    ): GameAction.MoveConqueredTroops? = gameState.turns.lastOrNull()?.actions
        ?.filterIsInstance<GameAction.MoveConqueredTroops>()
        ?.lastOrNull { it.attackActionIndex == attack.actionIndex }
}

data class ClientState(
    val playerId: Int,
    val gameState: GameState,
    val currentState: CurrentState,
    val mode: ClientMode,
    val uiState: UiState,
    val troopSlider: ClientTroopSlider?,
) {
    val inputEnabled: Boolean =
        gameState.players.getValue(currentState.playerId).controller == PlayerController.Human &&
            mode == ClientMode.Playing
}

data class ClientTroopSlider(
    val label: String,
    val min: Int,
    val max: Int,
    val value: Int,
)

sealed interface ClientMode {
    data object Playing : ClientMode
    data class Watching(val playerId: Int) : ClientMode
}

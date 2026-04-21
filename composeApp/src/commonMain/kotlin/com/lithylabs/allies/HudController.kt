package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import kotlinx.coroutines.flow.*

class HudController(
    sessionController: PlayerSessionController,
) {
    private var sessionController = sessionController
    private val _state = MutableStateFlow(sessionController.state.value.toHudUiState())
    val state: StateFlow<HudUiState> = _state.asStateFlow()
    private var unsubscribe = sessionController.addStateListener(::onSessionStateChanged)

    fun endPhase() {
        sessionController.endPhase()
    }

    fun tradeCards(cards: List<RiskCard>) {
        sessionController.tradeCards(cards)
    }

    fun changeTroopSlider(value: Int) {
        sessionController.changeTroopSlider(value)
    }

    fun showDefaultDraftSlider() {
        sessionController.showDefaultDraftSlider()
    }

    fun submitFortify() {
        sessionController.submitFortify()
    }

    fun cancelFortify() {
        sessionController.cancelFortify()
    }

    fun startReplay() {
        sessionController.startReplay()
    }

    fun attachSession(sessionController: PlayerSessionController) {
        if (this.sessionController === sessionController) {
            return
        }
        unsubscribe()
        this.sessionController = sessionController
        _state.value = sessionController.state.value.toHudUiState()
        unsubscribe = sessionController.addStateListener(::onSessionStateChanged)
    }

    fun dispose() {
        unsubscribe()
    }

    private fun onSessionStateChanged(sessionState: PlayerSessionUiState) {
        _state.value = sessionState.toHudUiState()
    }
}

private fun PlayerSessionUiState.toHudUiState(): HudUiState =
    HudUiState(
        localPlayerId = playerId,
        gameView = gameView,
        currentState = currentState,
        inputEnabled = inputEnabled,
        troopSlider = troopSlider,
        replayState = replayState,
        actions = actions,
    )

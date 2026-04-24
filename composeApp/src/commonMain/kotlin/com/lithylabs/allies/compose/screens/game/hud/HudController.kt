package com.lithylabs.allies.compose.screens.game.hud

import androidx.lifecycle.*
import com.lithylabs.allies.compose.screens.game.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import kotlinx.coroutines.flow.*

class HudController(
    private var sessionController: PlayerSessionController,
    private val onReady: () -> Unit,
) : ViewModel() {
    private var switchOverlayState: SwitchOverlayState? = null
    private val _state = MutableStateFlow(sessionController.state.value.toHudUiState(switchOverlayState))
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
        onReady()
    }

    fun setSwitchOverlayState(switchOverlayState: SwitchOverlayState?) {
        this.switchOverlayState = switchOverlayState
        _state.value = sessionController.state.value.toHudUiState(switchOverlayState)
    }

    fun clearSwitchOverlay() {
        setSwitchOverlayState(null)
    }

    fun attachSession(sessionController: PlayerSessionController) {
        if (this.sessionController === sessionController) {
            return
        }
        unsubscribe()
        this.sessionController = sessionController
        _state.value = sessionController.state.value.toHudUiState(switchOverlayState)
        unsubscribe = sessionController.addStateListener(::onSessionStateChanged)
    }

    fun dispose() {
        unsubscribe()
    }

    override fun onCleared() {
        dispose()
    }

    private fun onSessionStateChanged(sessionState: PlayerSessionUiState) {
        _state.value = sessionState.toHudUiState(switchOverlayState)
    }
}

private fun PlayerSessionUiState.toHudUiState(
    switchOverlayState: SwitchOverlayState?,
): HudUiState =
    HudUiState(
        localPlayerId = playerId,
        gameView = gameView,
        currentState = currentState,
        inputEnabled = inputEnabled,
        troopSlider = troopSlider,
        replayState = replayState,
        switchOverlayState = switchOverlayState,
        actions = actions,
    )

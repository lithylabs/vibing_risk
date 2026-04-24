package com.lithylabs.allies.compose.screens.game.map

import androidx.lifecycle.*
import com.lithylabs.allies.compose.screens.game.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import kotlinx.coroutines.flow.*

class MapController(
    private var sessionController: PlayerSessionController,
) : ViewModel() {
    private val _state = MutableStateFlow(sessionController.state.value.toMapUiState())
    val state: StateFlow<MapUiState> = _state.asStateFlow()
    private var unsubscribe = sessionController.addStateListener(::onSessionStateChanged)

    fun clickCountry(countryId: String, isDoubleClick: Boolean) {
        sessionController.clickCountry(countryId, isDoubleClick)
    }

    fun clickEmptyMap() {
        sessionController.clickEmptyMap()
    }

    fun attachSession(sessionController: PlayerSessionController) {
        if (this.sessionController === sessionController) {
            return
        }
        unsubscribe()
        this.sessionController = sessionController
        _state.value = sessionController.state.value.toMapUiState()
        unsubscribe = sessionController.addStateListener(::onSessionStateChanged)
    }

    fun dispose() {
        unsubscribe()
    }

    override fun onCleared() {
        dispose()
    }

    private fun onSessionStateChanged(sessionState: PlayerSessionUiState) {
        _state.value = sessionState.toMapUiState()
    }
}

private fun PlayerSessionUiState.toMapUiState(): MapUiState =
    MapUiState(
        localPlayerId = playerId,
        gameView = gameView,
        currentState = currentState,
        displayState = currentState
            .withPendingConqueredTroopMovePreview(actions, uiState)
            .withPendingFortifyPreview(uiState),
        uiState = uiState,
        draftedTroopsByCountry = GameLogic.currentDraftTroopsByCountry(actions, currentState),
        inputEnabled = inputEnabled,
        actions = actions,
    )

package com.lithylabs.allies.compose.screens.game.map

import androidx.lifecycle.*
import com.lithylabs.allies.compose.screens.game.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.ui.*
import kotlinx.coroutines.flow.*

class MapController(
    private var sessionController: PlayerSessionController,
    private val mapConfig: MapConfig,
) : ViewModel() {
    private var mapState = MapUiState()
    private val listeners = mutableSetOf<(MapUiState) -> Unit>()
    private val _state = MutableStateFlow(mapState)
    val state: StateFlow<MapUiState> = _state.asStateFlow()

    val mapStateValue: MapUiState
        get() = mapState

    fun addStateListener(listener: (MapUiState) -> Unit): () -> Unit {
        listeners += listener
        listener(state.value)
        return { listeners -= listener }
    }

    fun clickCountry(countryId: String, isDoubleClick: Boolean) {
        val sessionState = sessionController.state.value
        if (!sessionState.inputEnabled) {
            return
        }

        if (sessionState.currentState.phase == TurnPhase.Fortify && hasPendingFortify(sessionState)) {
            return
        }

        val result = UiLogic.clickCountry(
            uiState = mapState.toUiState(),
            currentState = sessionState.currentState,
            mapConfig = mapConfig,
            country = countryId,
            actionIndex = GameLogic.nextActionIndex(sessionState.actions),
            isDoubleClick = isDoubleClick,
        )
        val nextMapState = result.uiState.toMapUiState()
        if (result.action == null && nextMapState == mapState) {
            clearSelection()
            return
        }

        mapState = nextMapState
        emitMapState()

        result.action?.let { action ->
            sessionController.submitAction(action, ::handleActionResult)
        }
    }

    fun clickEmptyMap() {
        val sessionState = sessionController.state.value
        if (!sessionState.inputEnabled) {
            return
        }

        if (sessionState.currentState.phase == TurnPhase.Fortify && hasPendingFortify(sessionState)) {
            return
        }
        clearSelection()
    }

    fun clearSelection() {
        mapState = mapState.copy(
            selectedCountry = null,
            targetCountry = null,
        )
        emitMapState()
    }

    fun reset() {
        mapState = MapUiState()
        emitMapState()
    }

    fun setTroopSliderValue(value: Int) {
        mapState = mapState.copy(troopSliderValue = value)
        emitMapState()
    }

    fun attachSession(sessionController: PlayerSessionController) {
        if (this.sessionController === sessionController) {
            return
        }
        this.sessionController = sessionController
        reset()
    }

    fun dispose() {
        listeners.clear()
    }

    override fun onCleared() {
        dispose()
    }

    private fun emitMapState() {
        _state.value = mapState
        listeners.forEach { listener -> listener(mapState) }
    }

    private fun handleActionResult(resolvedAction: GameAction?) {
        val action = resolvedAction ?: sessionController.state.value.actions.lastOrNull()
        if (action is GameAction.AttackCountry && action.conquered) {
            mapState = mapState.copy(
                selectedCountry = action.defenderCountry,
                targetCountry = null,
                troopSliderValue = action.movedTroops,
            )
            emitMapState()
        }
    }

    private fun hasPendingFortify(sessionState: PlayerSessionUiState): Boolean =
        pendingFortifyTarget(sessionState) != null

    fun pendingFortifyTarget(sessionState: PlayerSessionUiState = sessionController.state.value): Pair<String, String>? =
        if (mapState.selectedCountry != null && mapState.targetCountry != null) {
            mapState.selectedCountry!! to mapState.targetCountry!!
        } else {
            GameLogic.pendingFortifyTarget(sessionState.actions)
        }
}

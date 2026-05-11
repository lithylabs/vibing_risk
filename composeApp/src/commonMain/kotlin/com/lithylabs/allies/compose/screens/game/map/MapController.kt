package com.lithylabs.allies.compose.screens.game.map

import androidx.lifecycle.*
import com.lithylabs.allies.compose.screens.game.*
import com.lithylabs.allies.local.eventbus.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.ui.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class MapController(
    private var sessionController: PlayerSessionController,
    private val mapConfig: MapConfig,
    eventBus: GameEventBus,
) : ViewModel(), PlayerUpdateEventListener {
    private var mapState = MapUiState()
    private val listeners = mutableSetOf<(MapUiState) -> Unit>()
    private val _state = MutableStateFlow(mapState)
    val state: StateFlow<MapUiState> = _state.asStateFlow()
    private val eventBusJob = viewModelScope.launch(context = Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
        eventBus.subscribe(this@MapController)
    }
    private var sessionStateJob = observeSession(sessionController)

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
            actionIndex = sessionState.latestActionIndex + 1,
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
            sessionController.submitAction(action)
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

    override fun onPlayerUpdate(event: PlayerUpdateEvent) {
        if (event.isReset) {
            reset()
        }
    }

    fun setTroopSliderValue(value: Int) {
        mapState = mapState.copy(troopSliderValue = value)
        emitMapState()
    }

    fun attachSession(sessionController: PlayerSessionController) {
        if (this.sessionController === sessionController) {
            return
        }
        sessionStateJob.cancel()
        this.sessionController = sessionController
        sessionStateJob = observeSession(sessionController)
        handleSessionState(sessionController.state.value)
        reset()
    }

    fun dispose() {
        eventBusJob.cancel()
        sessionStateJob.cancel()
        listeners.clear()
    }

    override fun onCleared() {
        dispose()
    }

    private fun emitMapState() {
        _state.value = mapState
        listeners.forEach { listener -> listener(mapState) }
    }

    private fun observeSession(sessionController: PlayerSessionController): Job =
        viewModelScope.launch(context = Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
            sessionController.state.collect { sessionState ->
                handleSessionState(sessionState)
            }
        }

    private fun handleSessionState(sessionState: PlayerSessionUiState) {
        val action = displayedActions(sessionState).lastOrNull()
        if (action is GameAction.AttackCountry && action.conquered) {
            if (mapState.targetCountry != action.defenderCountry) {
                return
            }
            if (mapState.selectedCountry == action.defenderCountry && mapState.targetCountry == null) {
                return
            }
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
            GameLogic.pendingFortifyTarget(displayedActions(sessionState))
        }

    private fun displayedActions(sessionState: PlayerSessionUiState): List<GameAction> =
        sessionState.allStepsReference
            .filter { step -> step.action.actionIndex <= sessionState.displayedActionIndex }
            .map(GameViewStep::action)
}

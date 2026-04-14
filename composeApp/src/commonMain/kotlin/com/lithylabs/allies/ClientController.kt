package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class ClientController(
    private val gameHost: GameHost,
    val playerId: Int,
) {
    private val _state = MutableStateFlow(gameHost.state.value.toClientState())
    val state: StateFlow<ClientState> = _state.asStateFlow()

    init {
        gameHost.scope.launch {
            gameHost.state.collect { gameState ->
                _state.value = gameState.toClientState()
            }
        }
    }

    fun submitAction(action: GameAction): GameActionResult {
        val result = gameHost.submitAction(action)
        _state.value = gameHost.state.value.toClientState()
        return result
    }

    fun updateConqueredMovedTroops(
        actionIndex: Int,
        movedTroops: Int,
    ): GameActionResult {
        val result = gameHost.updateConqueredMovedTroops(actionIndex, movedTroops)
        _state.value = gameHost.state.value.toClientState()
        return result
    }

    private fun GameState.toClientState(): ClientState = ClientState(
        playerId = playerId,
        gameState = this,
        currentState = GameLogic.projectCurrentState(this),
        mode = modeFor(this),
    )

    private fun modeFor(gameState: GameState): ClientMode {
        val currentState = GameLogic.projectCurrentState(gameState)
        return if (currentState.playerId == playerId) {
            ClientMode.Playing
        } else {
            ClientMode.Watching(currentState.playerId)
        }
    }
}

data class ClientState(
    val playerId: Int,
    val gameState: GameState,
    val currentState: CurrentState,
    val mode: ClientMode,
) {
    val inputEnabled: Boolean =
        gameState.players.getValue(currentState.playerId).controller == PlayerController.Human &&
            mode == ClientMode.Playing
}

sealed interface ClientMode {
    data object Playing : ClientMode
    data class Watching(val playerId: Int) : ClientMode
}

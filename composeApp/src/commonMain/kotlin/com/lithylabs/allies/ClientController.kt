package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.flow.*

class ClientController(
    initialGameState: GameState,
    val playerId: Int,
) {
    private val _viewState = MutableStateFlow(
        ClientViewState(
            playerId = playerId,
            mode = modeFor(initialGameState),
        )
    )
    val viewState: StateFlow<ClientViewState> = _viewState.asStateFlow()

    fun onHostStateChanged(gameState: GameState) {
        _viewState.value = ClientViewState(
            playerId = playerId,
            mode = modeFor(gameState),
        )
    }

    private fun modeFor(gameState: GameState): ClientMode {
        val currentState = GameLogic.projectCurrentState(gameState)
        return if (currentState.playerId == playerId) {
            ClientMode.Playing
        } else {
            ClientMode.Watching(currentState.playerId)
        }
    }
}

data class ClientViewState(
    val playerId: Int,
    val mode: ClientMode,
)

sealed interface ClientMode {
    data object Playing : ClientMode
    data class Watching(val playerId: Int) : ClientMode
}

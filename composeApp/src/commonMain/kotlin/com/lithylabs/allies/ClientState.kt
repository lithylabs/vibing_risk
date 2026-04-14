package com.lithylabs.allies

import com.lithylabs.allies.game.*

data class ClientState(
    val playerId: Int,
    val gameState: GameState,
    val actions: List<GameAction>,
    val currentState: GameState,
    val mode: ClientMode,
    val uiState: UiState,
    val troopSlider: ClientTroopSlider?,
) {
    val inputEnabled: Boolean =
        gameState.players.getValue(currentState.playerId).controller == PlayerController.Human &&
            mode == ClientMode.Playing
}

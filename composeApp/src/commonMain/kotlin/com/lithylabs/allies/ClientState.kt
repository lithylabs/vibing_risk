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
    val replayState: ReplayState = ReplayState.Idle,
) {
    val inputEnabled: Boolean =
        replayState == ReplayState.Idle &&
            gameState.players.getValue(currentState.playerId).playerType == PlayerType.Human &&
            mode == ClientMode.Playing
}

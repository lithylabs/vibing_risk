package com.lithylabs.allies

import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.player.*
import com.lithylabs.allies.shared.game.model.view.*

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

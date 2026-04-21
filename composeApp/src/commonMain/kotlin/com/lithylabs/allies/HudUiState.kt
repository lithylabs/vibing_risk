package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class HudUiState(
    val localPlayerId: Int,
    val gameView: GameView,
    val currentState: GameView,
    val inputEnabled: Boolean,
    val troopSlider: ClientTroopSlider?,
    val replayState: ReplayState,
    val actions: List<GameAction>,
)

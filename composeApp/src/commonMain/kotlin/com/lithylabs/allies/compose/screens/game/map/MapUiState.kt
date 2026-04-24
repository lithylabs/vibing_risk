package com.lithylabs.allies.compose.screens.game.map

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.ui.*

data class MapUiState(
    val localPlayerId: Int,
    val gameView: GameView,
    val currentState: GameView,
    val displayState: GameView,
    val uiState: UiState,
    val draftedTroopsByCountry: Map<String, Int>,
    val inputEnabled: Boolean,
    val actions: List<GameAction>,
)

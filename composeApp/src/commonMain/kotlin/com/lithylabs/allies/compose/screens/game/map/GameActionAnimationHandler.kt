package com.lithylabs.allies.compose.screens.game.map

import com.lithylabs.allies.shared.feature.game.domain.state.*

interface GameActionAnimationHandler {
    fun handle(
        action: GameAction,
        context: GameActionAnimationContext,
    )

    fun updateUiState(
        mapState: MapUiState,
        context: GameActionAnimationContext,
    ) = Unit
}

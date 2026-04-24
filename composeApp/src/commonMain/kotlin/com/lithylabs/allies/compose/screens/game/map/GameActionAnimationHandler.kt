package com.lithylabs.allies.compose.screens.game.map

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.ui.*

interface GameActionAnimationHandler {
    fun handle(
        action: GameAction,
        context: GameActionAnimationContext,
    )

    fun updateUiState(
        uiState: UiState,
        context: GameActionAnimationContext,
    ) = Unit
}

package com.lithylabs.allies.ui

import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.view.*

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

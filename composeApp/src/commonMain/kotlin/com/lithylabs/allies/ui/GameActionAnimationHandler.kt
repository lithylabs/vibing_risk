package com.lithylabs.allies.ui

import com.lithylabs.allies.game.*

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

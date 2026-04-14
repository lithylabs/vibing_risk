package com.lithylabs.allies.game

data class UiLogicResult(
    val uiState: UiState,
    val action: GameAction? = null,
)

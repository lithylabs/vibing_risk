package com.lithylabs.allies.shared.ui

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class UiLogicResult(
    val uiState: UiState,
    val action: GameAction? = null,
)

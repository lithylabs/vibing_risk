package com.lithylabs.allies.shared.game.logic

import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.view.*

data class UiLogicResult(
    val uiState: UiState,
    val action: GameAction? = null,
)

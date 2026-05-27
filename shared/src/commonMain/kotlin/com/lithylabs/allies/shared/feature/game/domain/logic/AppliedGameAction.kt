package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class AppliedGameAction(
    val action: GameAction,
    val gameState: GameState,
)

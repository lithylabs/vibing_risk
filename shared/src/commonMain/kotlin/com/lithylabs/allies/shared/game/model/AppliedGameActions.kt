package com.lithylabs.allies.shared.game.model

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class AppliedGameActions(
    val gameState: GameState,
    val actions: List<GameAction>,
)

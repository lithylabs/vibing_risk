package com.lithylabs.allies.shared.feature.game.domain.state

import com.lithylabs.allies.shared.game.model.*

data class GameStep(
    val action: GameAction,
    val view: GameView,
)
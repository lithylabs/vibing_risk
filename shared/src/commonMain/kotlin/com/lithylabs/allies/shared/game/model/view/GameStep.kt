package com.lithylabs.allies.shared.game.model.view

import com.lithylabs.allies.shared.game.model.*

data class GameStep(
    val action: GameAction,
    val view: GameView,
)

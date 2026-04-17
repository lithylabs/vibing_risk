package com.lithylabs.allies.shared.game.host

import com.lithylabs.allies.shared.game.model.view.*

data class PlayerGameUpdate(
    val playerId: Int,
    val steps: List<GameStep>,
)

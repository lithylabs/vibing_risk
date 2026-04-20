package com.lithylabs.allies.shared.game.host

import com.lithylabs.allies.shared.game.host.store.*

data class GameHostResult(
    val game: GameEntity,
    val result: GameActionResult,
)

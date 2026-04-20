package com.lithylabs.allies.shared.feature.game.api

import com.lithylabs.allies.shared.game.host.store.*

data class CreateGameResult(
    val gameId: String,
    val localPlayerId: Int,
    val game: GameEntity,
)

package com.lithylabs.allies.shared.game.host

data class CreateGameRequest(
    val aiCount: Int,
    val initialTroopsPerPlayer: Int = 0,
)

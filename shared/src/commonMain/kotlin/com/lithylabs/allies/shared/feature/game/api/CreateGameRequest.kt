package com.lithylabs.allies.shared.feature.game.api

data class CreateGameRequest(
    val aiCount: Int,
    val initialTroopsPerPlayer: Int = 0,
)
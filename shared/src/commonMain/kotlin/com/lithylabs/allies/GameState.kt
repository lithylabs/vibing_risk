package com.lithylabs.allies

data class GameState(
    val players: Map<Int, PlayerState>,
    val countries: Map<String, CountryState>,
)

data class PlayerState(
    val id: Int,
    val colorArgb: Int,
)

data class CountryState(
    val ownerId: Int,
    val troopCount: Int,
)

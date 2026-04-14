package com.lithylabs.allies.game

data class ContinentConfig(
    val id: String,
    val name: String,
    val countryIds: List<String>,
    val troopBonus: Int,
)

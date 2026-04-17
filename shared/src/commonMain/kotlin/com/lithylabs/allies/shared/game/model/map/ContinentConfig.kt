package com.lithylabs.allies.shared.game.model.map

data class ContinentConfig(
    val id: String,
    val name: String,
    val countryIds: List<String>,
    val troopBonus: Int,
)

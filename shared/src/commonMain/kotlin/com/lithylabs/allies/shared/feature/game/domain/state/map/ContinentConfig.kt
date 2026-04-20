package com.lithylabs.allies.shared.feature.game.domain.state.map

data class ContinentConfig(
    val id: String,
    val name: String,
    val countryIds: List<String>,
    val troopBonus: Int,
)

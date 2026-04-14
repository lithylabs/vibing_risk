package com.lithylabs.allies.game

data class MapConfig(
    val width: Double,
    val height: Double,
    val countries: List<MapCountryConfig>,
    val continents: List<ContinentConfig> = emptyList(),
)

data class ContinentConfig(
    val id: String,
    val name: String,
    val countryIds: List<String>,
    val troopBonus: Int,
)

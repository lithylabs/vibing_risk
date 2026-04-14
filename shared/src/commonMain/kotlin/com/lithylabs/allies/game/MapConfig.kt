package com.lithylabs.allies.game

data class MapConfig(
    val width: Double,
    val height: Double,
    val countries: List<MapCountryConfig>,
    val continents: List<ContinentConfig> = emptyList(),
)

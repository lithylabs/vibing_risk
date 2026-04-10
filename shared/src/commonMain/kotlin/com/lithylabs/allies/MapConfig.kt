package com.lithylabs.allies

data class MapConfig(
    val width: Double,
    val height: Double,
    val countries: List<MapCountryConfig>,
)

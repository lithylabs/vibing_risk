package com.lithylabs.allies.game

data class MapCountryConfig(
    val id: String,
    val name: String,
    val path: String,
    val connectedCountries: List<String> = emptyList(),
)

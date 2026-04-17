package com.lithylabs.allies.shared.game.model.map

data class MapCountryConfig(
    val id: String,
    val name: String,
    val path: String,
    val connectedCountries: List<String> = emptyList(),
)

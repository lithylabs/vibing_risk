package com.lithylabs.allies.shared.feature.game.domain.state.map

import kotlinx.serialization.*

@Serializable
data class MapCountryConfig(
    val id: String,
    val name: String,
    val path: String,
    val connectedCountries: List<String> = emptyList(),
)

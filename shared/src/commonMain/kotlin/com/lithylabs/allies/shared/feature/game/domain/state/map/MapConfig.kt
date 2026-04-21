package com.lithylabs.allies.shared.feature.game.domain.state.map

import kotlinx.serialization.*

@Serializable
data class MapConfig(
    val width: Double,
    val height: Double,
    val countries: List<MapCountryConfig>,
    val continents: List<ContinentConfig> = emptyList(),
)

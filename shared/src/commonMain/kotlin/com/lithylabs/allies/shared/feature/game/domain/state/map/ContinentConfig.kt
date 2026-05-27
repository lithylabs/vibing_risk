package com.lithylabs.allies.shared.feature.game.domain.state.map

import kotlinx.serialization.*

@Serializable
data class ContinentConfig(
    val id: String,
    val name: String,
    val countryIds: List<String>,
    val troopBonus: Int,
)

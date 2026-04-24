package com.lithylabs.allies.shared.feature.game.domain.state.map

import kotlinx.serialization.*

@Serializable
data class CountryState(
    override val ownerId: Int,
    override val troopCount: Int,
) : CountryData

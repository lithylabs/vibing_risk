package com.lithylabs.allies.shared.feature.game.domain.state.map

import kotlinx.serialization.*

@Serializable
data class CountryState(
    override val ownerId: String,
    override val troopCount: Int,
    val draftedTroops: Int = 0,
) : CountryData

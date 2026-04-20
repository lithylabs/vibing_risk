package com.lithylabs.allies.shared.feature.game.domain.state.map

data class CountryView(
    override val ownerId: Int,
    override val troopCount: Int,
) : CountryData

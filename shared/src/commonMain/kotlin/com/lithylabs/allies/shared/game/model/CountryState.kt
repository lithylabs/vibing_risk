package com.lithylabs.allies.shared.game.model

data class CountryState(
    override val ownerId: Int,
    override val troopCount: Int,
) : CountryData

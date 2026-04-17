package com.lithylabs.allies.shared.game.model.view

import com.lithylabs.allies.shared.game.model.*

data class CountryView(
    override val ownerId: Int,
    override val troopCount: Int,
) : CountryData

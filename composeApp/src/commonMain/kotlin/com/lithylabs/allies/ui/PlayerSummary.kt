package com.lithylabs.allies.ui

import com.lithylabs.allies.shared.game.model.view.*

internal data class PlayerSummary(
    val player: PlayerView,
    val countryCount: Int,
    val troopCount: Int,
    val cardCount: Int,
)

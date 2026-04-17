package com.lithylabs.allies.ui

import com.lithylabs.allies.shared.game.model.player.*

internal data class PlayerSummary(
    val player: PlayerState,
    val countryCount: Int,
    val troopCount: Int,
    val cardCount: Int,
)

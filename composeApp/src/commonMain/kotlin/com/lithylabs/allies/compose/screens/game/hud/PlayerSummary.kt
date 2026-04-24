package com.lithylabs.allies.compose.screens.game.hud

import com.lithylabs.allies.shared.feature.game.domain.state.*

internal data class PlayerSummary(
    val player: PlayerView,
    val countryCount: Int,
    val troopCount: Int,
    val cardCount: Int,
)

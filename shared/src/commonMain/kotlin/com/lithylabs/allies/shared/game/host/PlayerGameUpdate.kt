package com.lithylabs.allies.shared.game.host

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class PlayerGameUpdate(
    val playerId: Int,
    val steps: List<GameViewStep>,
)

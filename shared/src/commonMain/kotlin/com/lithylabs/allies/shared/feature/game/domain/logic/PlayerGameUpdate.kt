package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class PlayerGameUpdate(
    val playerId: String,
    val steps: List<GameViewStep>,
)

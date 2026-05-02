package com.lithylabs.allies.local.eventbus

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class ResetEvent(
    val playerId: String,
    val steps: List<GameViewStep>,
) : GameEvent

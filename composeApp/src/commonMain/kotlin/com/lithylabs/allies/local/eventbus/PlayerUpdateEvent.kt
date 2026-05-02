package com.lithylabs.allies.local.eventbus

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class PlayerUpdateEvent(
    val playerId: String,
    val steps: List<GameViewStep>,
) : GameEvent

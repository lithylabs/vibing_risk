package com.lithylabs.allies.local.eventbus

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class PlayerUpdateEvent(
    val playerId: Int,
    val steps: List<GameViewStep>,
) : GameEvent

package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.logic.*

interface ServerEventBus {
    fun publishToGame(
        gameId: String,
        updates: List<PlayerGameUpdate>,
    )
}

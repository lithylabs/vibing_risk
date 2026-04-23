package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.service.*

class NoOpServerEventBus : ServerEventBus {
    override fun publishToGame(
        gameId: String,
        updates: List<PlayerGameUpdate>,
    ) = Unit
}

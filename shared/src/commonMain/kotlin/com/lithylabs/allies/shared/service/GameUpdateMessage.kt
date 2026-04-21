package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.logic.*

data class GameUpdateMessage(
    val update: PlayerGameUpdate,
) : UpdateMessage
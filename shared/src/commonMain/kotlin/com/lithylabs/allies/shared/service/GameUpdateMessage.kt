package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.game.host.*

data class GameUpdateMessage(
    val update: PlayerGameUpdate,
) : UpdateMessage
package com.lithylabs.allies.shared.game.service

import com.lithylabs.allies.shared.game.host.*

data class GameUpdateMessage(
    val update: PlayerGameUpdate,
) : UpdateMessage
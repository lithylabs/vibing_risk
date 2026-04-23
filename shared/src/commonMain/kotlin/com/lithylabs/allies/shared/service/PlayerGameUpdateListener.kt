package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.logic.*

fun interface PlayerGameUpdateListener {
    fun receive(update: PlayerGameUpdate)
}

package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*

fun interface PlayerUpdateListener {
    fun update(
        playerId: Int,
        steps: List<GameViewStep>,
    )

    fun reset(
        playerId: Int,
        steps: List<GameViewStep>,
    ) {
        update(playerId, steps)
    }
}

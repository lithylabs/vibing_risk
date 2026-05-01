package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*

fun interface PlayerUpdateListener {
    fun onUpdate(
        playerId: Int,
        steps: List<GameViewStep>,
    )

    fun onReset(
        playerId: Int,
        steps: List<GameViewStep>,
    ) {
        onUpdate(playerId, steps)
    }
}

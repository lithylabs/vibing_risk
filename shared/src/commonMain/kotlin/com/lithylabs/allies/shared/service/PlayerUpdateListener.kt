package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*

fun interface PlayerUpdateListener {
    fun onUpdate(
        playerId: String,
        steps: List<GameViewStep>,
    )

    fun onReset(
        playerId: String,
        steps: List<GameViewStep>,
    ) {
        onUpdate(playerId, steps)
    }
}

package com.lithylabs.allies.shared.game.service

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class RemoteGameBootstrap(
    val gameId: String,
    val playerId: Int,
    val initialView: GameView,
    val initialSteps: List<GameViewStep>,
)

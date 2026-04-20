package com.lithylabs.allies.shared.game.service

import com.lithylabs.allies.shared.game.model.view.*

data class RemoteGameBootstrap(
    val gameId: String,
    val playerId: Int,
    val initialView: GameView,
    val initialSteps: List<GameStep>,
)

package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlinx.serialization.*

@Serializable
data class RemoteGameBootstrap(
    val gameId: String,
    val playerId: Int,
    val initialView: GameView,
    val initialSteps: List<GameViewStep>,
)

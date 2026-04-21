package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlinx.serialization.*

@Serializable
data class JoinedGameState(
    val gameId: String,
    val mapConfig: MapConfig,
    val playerSteps: Map<Int, List<GameViewStep>>,
    val activePlayerId: Int,
)

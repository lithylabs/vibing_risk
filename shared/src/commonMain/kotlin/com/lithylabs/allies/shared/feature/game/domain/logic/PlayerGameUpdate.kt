package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlinx.serialization.*

@Serializable
data class PlayerGameUpdate(
    val playerId: String,
    val latestGameView: GameView,
    val actions: List<GameAction>,
)

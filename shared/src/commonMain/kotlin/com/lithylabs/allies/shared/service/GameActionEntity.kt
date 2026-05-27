package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlinx.serialization.*

@Serializable
data class GameActionEntity(
    val gameId: String,
    val actionIndex: Int,
    val action: GameAction,
)

fun GameAction.toEntity(gameId: String): GameActionEntity =
    GameActionEntity(
        gameId = gameId,
        actionIndex = actionIndex,
        action = withoutComment(),
    )

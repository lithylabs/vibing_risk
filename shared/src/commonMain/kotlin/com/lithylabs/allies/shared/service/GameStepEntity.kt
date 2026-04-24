package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlinx.serialization.*

@Serializable
data class GameStepEntity(
    val gameId: String,
    val actionIndex: Int,
    val step: GameStep,
)

fun GameStep.toEntity(gameId: String): GameStepEntity =
    GameStepEntity(
        gameId = gameId,
        actionIndex = action.actionIndex,
        step = this,
    )

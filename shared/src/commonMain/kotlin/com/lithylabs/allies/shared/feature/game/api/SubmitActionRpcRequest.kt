package com.lithylabs.allies.shared.feature.game.api

import com.lithylabs.allies.shared.game.model.*

data class SubmitActionRpcRequest(
    val gameId: String,
    val action: GameAction,
)

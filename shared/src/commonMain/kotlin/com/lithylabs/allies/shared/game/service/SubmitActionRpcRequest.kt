package com.lithylabs.allies.shared.game.service

import com.lithylabs.allies.shared.game.model.*

data class SubmitActionRpcRequest(
    val gameId: String,
    val action: GameAction,
)

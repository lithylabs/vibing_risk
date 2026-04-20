package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.api.*
import com.lithylabs.allies.shared.game.service.*

interface GameApi {
    fun createAiGame(request: CreateAiGameRpcRequest): CreateAiGameRpcResponse
    fun submitAction(request: SubmitActionRpcRequest): SubmitActionRpcResponse
}

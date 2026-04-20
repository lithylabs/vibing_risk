package com.lithylabs.allies

import com.lithylabs.allies.shared.game.service.*

interface GameApi {
    fun createAiGame(request: CreateAiGameRpcRequest): CreateAiGameRpcResponse
    fun submitAction(request: SubmitActionRpcRequest): SubmitActionRpcResponse
}

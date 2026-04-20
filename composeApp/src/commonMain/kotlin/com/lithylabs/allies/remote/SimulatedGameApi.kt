package com.lithylabs.allies.remote

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.api.*
import com.lithylabs.allies.shared.game.service.*

class SimulatedGameApi(
    private val handler: SimulatedGameRpcHandler,
) : GameApi {
    override fun createAiGame(request: CreateAiGameRpcRequest): CreateAiGameRpcResponse {
        return handler.handle(request)
    }

    override fun submitAction(request: SubmitActionRpcRequest): SubmitActionRpcResponse {
        return handler.handle(request)
    }
}
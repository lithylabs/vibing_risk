package com.lithylabs.allies.remote

import com.lithylabs.allies.local.*
import com.lithylabs.allies.shared.feature.game.api.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.model.view.*
import com.lithylabs.allies.shared.game.service.*

class SimulatedGameRpcHandler(
    private val mapConfig: MapConfig,
    private val updateSubscriptionHub: UpdateSubscriptionHub,
) {
    private val gameStore = InMemoryGameStore()
    private val commandService = GameCommandService(
        gameStore = gameStore,
        updateSubscriptionHub = updateSubscriptionHub,
        mapConfig = mapConfig,
    )
    private var nextGameId = 1

    fun handle(request: CreateAiGameRpcRequest): CreateAiGameRpcResponse {
        val localPlayerId = 0
        val playerIds = (0..request.aiCount).toList()
        val playerControllers = playerIds.associateWith { playerId ->
            if (playerId == localPlayerId) PlayerController.Human else PlayerController.RandomAi
        }
        val gameId = "remote-${nextGameId++}"
        val game = commandService.createGame(
            gameId = gameId,
            playerIds = playerIds,
            playerControllers = playerControllers,
        )
        return CreateAiGameRpcResponse(
            bootstrap = RemoteGameBootstrap(
                gameId = game.id,
                playerId = localPlayerId,
                initialView = game.gameState.toView(localPlayerId),
                initialSteps = game.toSteps(localPlayerId),
            )
        )
    }

    fun handle(request: SubmitActionRpcRequest): SubmitActionRpcResponse =
        SubmitActionRpcResponse(
            result = commandService.submitAction(request.gameId, request.action),
        )
}
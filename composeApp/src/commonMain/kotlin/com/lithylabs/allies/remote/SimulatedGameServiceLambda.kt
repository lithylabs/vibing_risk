package com.lithylabs.allies.remote

import com.lithylabs.allies.local.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.model.view.*
import com.lithylabs.allies.shared.service.*

class SimulatedGameServiceLambda(
    private val mapConfig: MapConfig,
    private val updateSubscriptionHub: UpdateSubscriptionHub,
) {
    private val gameStore = InMemoryGameStore()
    private val commandService = GameService(
        gameStore = gameStore,
        updateSubscriptionHub = updateSubscriptionHub,
        mapConfig = mapConfig,
    )
    private var nextGameId = 1

    fun handleRequest(request: GameServiceRequest): GameServiceResponse =
        when (request) {
            is GameServiceRequest.CreateAiGame -> GameServiceResponse.CreateAiGame(
                bootstrap = createAiGame(request),
            )

            is GameServiceRequest.SubmitAction -> GameServiceResponse.SubmitAction(
                result = submitAction(request),
            )

            GameServiceRequest.Subscribe -> error("Subscribe is not implemented in SimulatedGameServiceLambda.")
        }

    private fun createAiGame(request: GameServiceRequest.CreateAiGame): RemoteGameBootstrap {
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
        return RemoteGameBootstrap(
            gameId = game.id,
            playerId = localPlayerId,
            initialView = game.gameState.toView(localPlayerId),
            initialSteps = game.toSteps(localPlayerId),
        )
    }

    private fun submitAction(request: GameServiceRequest.SubmitAction): GameActionResult =
        commandService.submitAction(request.gameId, request.action)
}

package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.service.*

class GameServiceLambda(
    private val gameService: GameService = GameService(
        playerStore = DynamoPlayerStore(),
        gameStore = DynamoGameStore(),
        gameSetupStore = DynamoGameSetupStore(),
    ),
) : SerializableLambda<GameServiceRequest, GameServiceResponse>(
    requestSerializer = GameServiceRequest.serializer(),
    responseSerializer = GameServiceResponse.serializer(),
) {
    override fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        request: GameServiceRequest,
        context: Context,
    ): GameServiceResponse {
        context.logger.log("Handling game service request: ${request::class.simpleName}")
        return gameService.handle(request)
    }
}

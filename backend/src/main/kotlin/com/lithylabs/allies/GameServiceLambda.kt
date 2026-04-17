package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.game.service.*

class GameServiceLambda : SerializableLambda<GameServiceRequest, GameServiceResponse>(
    requestSerializer = GameServiceRequest.serializer(),
    responseSerializer = GameServiceResponse.serializer(),
) {
    override fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        request: GameServiceRequest,
        context: Context,
    ): GameServiceResponse {
        val requestType = GameServiceRequestType.fromWireName(request.type)
            ?: throw IllegalArgumentException("Request type is required.")

        context.logger.log("Handling game service request: ${requestType.wireName}")

        return when (requestType) {
            GameServiceRequestType.SubmitAction -> buildSubmitActionStubResponse()
            GameServiceRequestType.Subscribe -> buildSubscribeStubResponse()
        }
    }

    private fun buildSubmitActionStubResponse(): GameServiceResponse =
        GameServiceResponse(
            type = GameServiceRequestType.SubmitAction.wireName,
            status = "stubbed",
        )

    private fun buildSubscribeStubResponse(): GameServiceResponse =
        GameServiceResponse(
            type = GameServiceRequestType.Subscribe.wireName,
            status = "stubbed",
        )
}

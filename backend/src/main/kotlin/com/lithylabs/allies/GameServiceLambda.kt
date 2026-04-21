package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.service.*

class GameServiceLambda : SerializableLambda<GameServiceRequest, GameServiceResponse>(
    requestSerializer = GameServiceRequest.serializer(),
    responseSerializer = GameServiceResponse.serializer(),
) {
    override fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        request: GameServiceRequest,
        context: Context,
    ): GameServiceResponse {
        context.logger.log("Handling game service request: ${request::class.simpleName}")

        return when (request) {
            is GameServiceRequest.CreateAiGame -> buildCreateAiGameStubResponse()
            is GameServiceRequest.SubmitAction -> buildSubmitActionStubResponse()
            GameServiceRequest.Subscribe -> buildSubscribeStubResponse()
        }
    }

    private fun buildCreateAiGameStubResponse(): GameServiceResponse =
        GameServiceResponse.CreateAiGameStub(
            status = "stubbed",
        )

    private fun buildSubmitActionStubResponse(): GameServiceResponse =
        GameServiceResponse.SubmitActionStub(
            status = "stubbed",
        )

    private fun buildSubscribeStubResponse(): GameServiceResponse =
        GameServiceResponse.Subscribe(
            status = "stubbed",
        )
}

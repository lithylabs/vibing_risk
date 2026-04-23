package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.service.*

class GameServiceLambda : SerializableLambda<GameServiceRequest, GameServiceResponse>(
    requestSerializer = GameServiceRequest.serializer(),
    responseSerializer = GameServiceResponse.serializer(),
) {
    private val loginMgr = LoginMgr()

    override fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        request: GameServiceRequest,
        context: Context,
    ): GameServiceResponse {
        context.logger.log("Handling game service request: ${request::class.simpleName}")

        return when (request) {
            is GameServiceRequest.Login -> GameServiceResponse.Login(
                playerId = loginMgr.login(request.username),
            )
            is GameServiceRequest.CreateGame -> buildCreateGameStubResponse()
            is GameServiceRequest.JoinGame -> buildJoinGameStubResponse()
            is GameServiceRequest.LeaveGame -> buildLeaveGameStubResponse()
            is GameServiceRequest.SubmitAction -> buildSubmitActionStubResponse()
        }
    }

    private fun buildCreateGameStubResponse(): GameServiceResponse =
        GameServiceResponse.CreateGameStub(
            status = "stubbed",
        )

    private fun buildJoinGameStubResponse(): GameServiceResponse =
        GameServiceResponse.JoinGameStub(
            status = "stubbed",
        )

    private fun buildLeaveGameStubResponse(): GameServiceResponse =
        GameServiceResponse.LeaveGameStub(
            status = "stubbed",
        )

    private fun buildSubmitActionStubResponse(): GameServiceResponse =
        GameServiceResponse.SubmitActionStub(
            status = "stubbed",
        )
}

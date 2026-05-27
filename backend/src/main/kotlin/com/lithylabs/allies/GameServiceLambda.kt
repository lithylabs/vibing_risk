package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.service.*

class GameServiceLambda(
    private val gameService: GameService = GameService(
        playerStore = DynamoPlayerStore(),
        gameStore = DynamoGameStore(),
        gameSetupStore = DynamoGameSetupStore(),
        aiMemoryStore = DynamoAiMemoryStore(),
    ),
) : RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {
    override fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        context: Context,
    ): APIGatewayProxyResponseEvent {
        val endpoint = GameServiceEndpoint(
            gameService = gameService,
            logger = LambdaGameRequestLogger(context),
        )
        val response = endpoint.handle(
            GameEndpointRequest(
                body = input.body,
                method = input.httpMethod.orEmpty(),
                path = input.path.orEmpty(),
                requestId = context.awsRequestId,
            )
        )
        return APIGatewayProxyResponseEvent()
            .withStatusCode(response.statusCode)
            .withHeaders(response.headers)
            .withBody(response.body)
    }
}

private class LambdaGameRequestLogger(
    private val context: Context,
) : GameRequestLogger {
    override fun info(message: String) {
        context.logger.log("level=INFO function=${context.functionName} $message\n")
    }

    override fun warn(message: String) {
        context.logger.log("level=WARN function=${context.functionName} $message\n")
    }

    override fun error(message: String, error: Throwable?) {
        context.logger.log(
            buildString {
                append("level=ERROR function=").append(context.functionName).append(' ').append(message)
                if (error != null) {
                    append(" errorClass=").append(error::class.qualifiedName)
                    append(" errorMessage=").append(error.message)
                    append('\n').append(error.stackTraceText())
                }
                append('\n')
            }
        )
    }
}

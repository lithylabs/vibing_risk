package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import kotlinx.serialization.json.*
import kotlin.test.*

class GameServiceLambdaTest {
    private val handler = GameServiceLambda()
    private val json = Json { classDiscriminator = "type" }

    @Test
    fun `login returns same player id for same username`() {
        val firstResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.Login(username = "jeff"),
                )
            ),
            context = GameServiceTestContext(),
        )
        val secondResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.Login(username = "jeff"),
                )
            ),
            context = GameServiceTestContext(),
        )
        val firstLogin = json.decodeFromString(GameServiceResponse.serializer(), firstResult.body ?: "")
        val secondLogin = json.decodeFromString(GameServiceResponse.serializer(), secondResult.body ?: "")

        assertTrue(firstLogin is GameServiceResponse.Login)
        assertTrue(secondLogin is GameServiceResponse.Login)
        assertEquals(firstLogin.playerId, secondLogin.playerId)
        assertTrue(firstLogin.playerId in 1000..9999)
    }

    @Test
    fun stubsSubmitActionRequests() {
        val result = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.SubmitAction(
                        gameId = "game-1",
                        viewerPlayerId = 0,
                        action = GameAction.EndTurn(
                            actionIndex = 1,
                            playerId = 0,
                        ),
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )

        assertEquals(200, result.statusCode)
        assertEquals("""{"type":"submitActionStub","status":"stubbed"}""", result.body)
    }

    @Test
    fun stubsJoinGameRequests() {
        val result = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.JoinGame(
                        gameId = "game-1",
                        playerIds = listOf(-1, 0),
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )

        assertEquals(200, result.statusCode)
        assertEquals("""{"type":"joinGameStub","status":"stubbed"}""", result.body)
    }

    @Test
    fun `returns structured 400 when request type is missing`() {
        val result = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody("""{"username":"jeffrey"}"""),
            context = GameServiceTestContext(),
        )

        assertEquals(400, result.statusCode)
        assertEquals(
            """{"error":"invalid_request","message":"Request body must include type.","expectedTypeField":"type","example":{"type":"login","username":"jeffrey"}}""",
            result.body,
        )
    }
}

private class GameServiceTestContext : Context {
    override fun getAwsRequestId(): String = "test-request-id"

    override fun getLogGroupName(): String = "test-log-group"

    override fun getLogStreamName(): String = "test-log-stream"

    override fun getFunctionName(): String = "game-service"

    override fun getFunctionVersion(): String = "1"

    override fun getInvokedFunctionArn(): String = "arn:aws:lambda:test"

    override fun getIdentity(): CognitoIdentity? = null

    override fun getClientContext(): ClientContext? = null

    override fun getRemainingTimeInMillis(): Int = 30_000

    override fun getMemoryLimitInMB(): Int = 512

    override fun getLogger(): LambdaLogger =
        object : LambdaLogger {
            override fun log(message: String) = Unit

            override fun log(message: ByteArray) = Unit
        }
}

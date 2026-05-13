package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import kotlinx.serialization.builtins.*
import kotlinx.serialization.json.*
import java.util.*
import kotlin.test.*

class GameServiceLambdaTest {
    private val json = Json { classDiscriminator = "type" }

    @Test
    fun `login returns same player id for same username`() {
        val handler = GameServiceLambda(gameService = testGameService())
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
        assertIsUuid(firstLogin.playerId)
    }

    @Test
    fun `play remote join and submit action requests return real responses`() {
        val handler = GameServiceLambda(gameService = testGameService())
        val loginResponses = (1..6).map { playerNumber ->
            val loginResult = handler.handleRequest(
                input = APIGatewayProxyRequestEvent().withBody(
                    json.encodeToString(
                        GameServiceRequest.serializer(),
                        GameServiceRequest.Login(username = "remote-player-$playerNumber"),
                    )
                ),
                context = GameServiceTestContext(),
            )
            assertEquals(200, loginResult.statusCode)
            json.decodeFromString(GameServiceResponse.serializer(), loginResult.body ?: "").also { response ->
                assertTrue(response is GameServiceResponse.Login)
                assertIsUuid(response.playerId)
            } as GameServiceResponse.Login
        }
        val loginResponse = loginResponses.first()

        val playRemoteResponses = loginResponses.map { response ->
            val playRemoteResult = handler.handleRequest(
                input = APIGatewayProxyRequestEvent().withBody(
                    json.encodeToString(
                        GameServiceRequest.serializer(),
                        GameServiceRequest.PlayRemote(
                            playerId = response.playerId,
                        ),
                    )
                ),
                context = GameServiceTestContext(),
            )
            assertEquals(200, playRemoteResult.statusCode)
            json.decodeFromString(GameServiceResponse.serializer(), playRemoteResult.body ?: "").also {
                assertTrue(it is GameServiceResponse.PlayRemote)
                assertIsUuid(it.setup.id)
            } as GameServiceResponse.PlayRemote
        }

        val checkResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.CheckRemotePlayStatus(
                        setupId = playRemoteResponses.first().setup.id,
                        playerId = loginResponse.playerId,
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )
        val checkResponse = json.decodeFromString(GameServiceResponse.serializer(), checkResult.body ?: "")
        assertTrue(checkResponse is GameServiceResponse.CheckRemotePlayStatus)
        val gameId = checkResponse.setup.startedGameId ?: error("Expected remote setup to start")
        assertIsUuid(gameId)
        val gamePlayerId = loginResponse.playerId

        val joinResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.JoinGame(
                        gameId = gameId,
                        playerId = gamePlayerId,
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )
        val joinResponse = json.decodeFromString(GameServiceResponse.serializer(), joinResult.body ?: "")
        assertTrue(joinResponse is GameServiceResponse.JoinGame)
        val joinedState = joinResponse.state
        val ownedCountry = joinedState.initialUpdate.latestGameView.map.entries.first { (_, country) ->
            country.ownerId == gamePlayerId
        }.key

        val submitResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.SubmitAction(
                        gameId = gameId,
                        viewerPlayerId = gamePlayerId,
                        action = GameAction.AdjustDraftTroops(
                            actionIndex = joinedState.initialUpdate.actions.last().actionIndex + 1,
                            country = ownedCountry,
                            numberTroops = 1,
                            playerId = gamePlayerId,
                        ),
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )
        val submitResponse = json.decodeFromString(GameServiceResponse.serializer(), submitResult.body ?: "")
        val joinedLatestActionIndex = joinedState.initialUpdate.actions.last().actionIndex
        val updatesResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.GetGameUpdates(
                        gameId = gameId,
                        playerId = gamePlayerId,
                        afterActionIndex = joinedLatestActionIndex,
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )
        val updatesResponse = json.decodeFromString(GameServiceResponse.serializer(), updatesResult.body ?: "")
        assertTrue(updatesResponse is GameServiceResponse.GetGameUpdates)

        assertEquals(200, checkResult.statusCode)
        assertEquals(200, joinResult.statusCode)
        assertEquals(200, submitResult.statusCode)
        assertEquals(200, updatesResult.statusCode)
        assertTrue(submitResponse is GameServiceResponse.SubmitAction)
        assertFalse(submitResponse.result.rejected)
        assertEquals(submitResponse.result.update.actions, updatesResponse.update.actions)
        assertEquals(submitResponse.result.update.latestGameView, updatesResponse.update.latestGameView)
    }

    @Test
    fun `returns structured user error when request type is missing`() {
        val handler = GameServiceLambda(gameService = testGameService())
        val result = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody("""{"username":"jeffrey"}"""),
            context = GameServiceTestContext(),
        )

        val body = json.parseToJsonElement(result.body ?: "").jsonObject
        assertEquals(460, result.statusCode)
        assertEquals("request_type_missing", body.getValue("error").jsonPrimitive.content)
        assertEquals("User", body.getValue("type").jsonPrimitive.content)
        assertEquals("Request body must include type.", body.getValue("message").jsonPrimitive.content)
        assertEquals("test-request-id", body.getValue("requestId").jsonPrimitive.content)
        assertEquals("type", body.getValue("expectedTypeField").jsonPrimitive.content)
        assertEquals("login", body.getValue("example").jsonObject.getValue("type").jsonPrimitive.content)
    }

    @Test
    fun `returns structured app error when username is blank`() {
        val handler = GameServiceLambda(gameService = testGameService())
        val logs = mutableListOf<String>()
        val result = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.Login(username = "   "),
                )
            ),
            context = GameServiceTestContext(logs),
        )

        val body = json.parseToJsonElement(result.body ?: "").jsonObject
        assertEquals(460, result.statusCode)
        assertEquals("username_blank", body.getValue("error").jsonPrimitive.content)
        assertEquals("User", body.getValue("type").jsonPrimitive.content)
        assertEquals("Username must not be blank.", body.getValue("message").jsonPrimitive.content)
        assertEquals("test-request-id", body.getValue("requestId").jsonPrimitive.content)
        assertTrue(logs.any { log -> "level=WARN" in log && "request complete" in log && "username_blank" in log })
    }

    @Test
    fun `returns generic structured server error and logs stack trace for unexpected exception`() {
        val handler = GameServiceThrowingLambda()
        val logs = mutableListOf<String>()
        val result = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody("""{"name":"jeff"}"""),
            context = GameServiceTestContext(logs),
        )

        val body = json.parseToJsonElement(result.body ?: "").jsonObject
        assertEquals(560, result.statusCode)
        assertEquals("internal_server_error", body.getValue("error").jsonPrimitive.content)
        assertEquals("Server", body.getValue("type").jsonPrimitive.content)
        assertEquals("Request failed.", body.getValue("message").jsonPrimitive.content)
        assertEquals("test-request-id", body.getValue("requestId").jsonPrimitive.content)
        assertFalse((result.body ?: "").contains("boom"))
        assertTrue(logs.any { log -> "Unhandled request error" in log && "boom" in log && "GameServiceThrowingLambda" in log })
    }
}

private fun testGameService(): GameService =
    GameService(
        playerStore = InMemoryPlayerStore(),
        gameStore = InMemoryGameStore(),
        gameSetupStore = InMemoryGameSetupStore(),
    )

private fun assertIsUuid(value: String) {
    UUID.fromString(value)
}

private class GameServiceThrowingLambda : SerializableLambda<HelloWorldRequest?, HelloWorldResponse>(
    requestSerializer = HelloWorldRequest.serializer().nullable,
    responseSerializer = HelloWorldResponse.serializer(),
) {
    override fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        request: HelloWorldRequest?,
        context: Context,
    ): HelloWorldResponse {
        error("boom")
    }
}

private class GameServiceTestContext(
    private val logs: MutableList<String> = mutableListOf(),
) : Context {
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
            override fun log(message: String) {
                logs += message
            }

            override fun log(message: ByteArray) {
                logs += message.decodeToString()
            }
        }
}

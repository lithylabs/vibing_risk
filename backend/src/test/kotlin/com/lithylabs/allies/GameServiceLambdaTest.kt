package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import kotlinx.serialization.builtins.*
import kotlinx.serialization.json.*
import kotlin.test.*

class GameServiceLambdaTest {
    private val json = Json { classDiscriminator = "type" }

    @Test
    fun `login returns same player id for same username`() {
        val handler = GameServiceLambda(
            playerStore = InMemoryPlayerStore(),
            newPlayerId = { "player-jeff" },
            gameStore = InMemoryGameStore(),
            gameSetupStore = InMemoryGameSetupStore(),
        )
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
        assertEquals("player-jeff", firstLogin.playerId)
    }

    @Test
    fun `play remote join and submit action requests return real responses`() {
        var now = 0L
        val handler = GameServiceLambda(
            currentTimeMillis = { now },
            playerStore = InMemoryPlayerStore(),
            newPlayerId = { "player-remote" },
            gameStore = InMemoryGameStore(),
            gameSetupStore = InMemoryGameSetupStore(),
        )
        val loginResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.Login(username = "remote-player"),
                )
            ),
            context = GameServiceTestContext(),
        )
        val loginResponse = json.decodeFromString(GameServiceResponse.serializer(), loginResult.body ?: "")
        assertTrue(loginResponse is GameServiceResponse.Login)

        val playRemoteResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.PlayRemote(
                        playerId = loginResponse.playerId,
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )
        val playRemoteResponse = json.decodeFromString(GameServiceResponse.serializer(), playRemoteResult.body ?: "")
        assertTrue(playRemoteResponse is GameServiceResponse.PlayRemote)

        now = 61_000L
        val checkResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.CheckRemotePlayStatus(
                        setupId = playRemoteResponse.setup.id,
                        playerId = loginResponse.playerId,
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )
        val checkResponse = json.decodeFromString(GameServiceResponse.serializer(), checkResult.body ?: "")
        assertTrue(checkResponse is GameServiceResponse.CheckRemotePlayStatus)
        val gameId = checkResponse.setup.startedGameId ?: error("Expected remote setup to start")
        val gamePlayerId = checkResponse.setup.gamePlayerAssignments.getValue(loginResponse.playerId)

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
        val ownedCountry = joinedState.initialSteps.last().view.map.entries.first { (_, country) ->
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
                            actionIndex = joinedState.initialSteps.last().action.actionIndex + 1,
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
        val joinedLatestActionIndex = joinedState.initialSteps.last().action.actionIndex
        val eventsResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.GetEvents(
                        gameId = gameId,
                        playerId = gamePlayerId,
                        afterActionIndex = joinedLatestActionIndex,
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )
        val eventsResponse = json.decodeFromString(GameServiceResponse.serializer(), eventsResult.body ?: "")
        assertTrue(eventsResponse is GameServiceResponse.GetEvents)

        assertEquals(200, loginResult.statusCode)
        assertEquals(200, playRemoteResult.statusCode)
        assertEquals(200, checkResult.statusCode)
        assertEquals(200, joinResult.statusCode)
        assertEquals(200, submitResult.statusCode)
        assertEquals(200, eventsResult.statusCode)
        assertTrue(submitResponse is GameServiceResponse.SubmitAction)
        assertNotNull(submitResponse.playerStep)
        assertEquals(listOf(submitResponse.playerStep), eventsResponse.events)
    }

    @Test
    fun `returns structured user error when request type is missing`() {
        val handler = GameServiceLambda(
            playerStore = InMemoryPlayerStore(),
            newPlayerId = { "player-any" },
            gameStore = InMemoryGameStore(),
            gameSetupStore = InMemoryGameSetupStore(),
        )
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
        val handler = GameServiceLambda(
            playerStore = InMemoryPlayerStore(),
            newPlayerId = { "player-any" },
            gameStore = InMemoryGameStore(),
            gameSetupStore = InMemoryGameSetupStore(),
        )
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
        assertTrue(logs.any { log -> "Application request error" in log && "username_blank" in log })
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

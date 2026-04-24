package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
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
                        mapConfig = testMapConfig(),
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
                        playerIds = listOf(gamePlayerId),
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )
        val joinResponse = json.decodeFromString(GameServiceResponse.serializer(), joinResult.body ?: "")
        assertTrue(joinResponse is GameServiceResponse.JoinGame)
        val joinedState = joinResponse.state
        val ownedCountry = joinedState.playerSteps.getValue(gamePlayerId).last().view.map.entries.first { (_, country) ->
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
                            actionIndex = joinedState.playerSteps.getValue(gamePlayerId).last().action.actionIndex + 1,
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

        assertEquals(200, loginResult.statusCode)
        assertEquals(200, playRemoteResult.statusCode)
        assertEquals(200, checkResult.statusCode)
        assertEquals(200, joinResult.statusCode)
        assertEquals(200, submitResult.statusCode)
        assertTrue(submitResponse is GameServiceResponse.SubmitAction)
        assertNotNull(submitResponse.playerStep)
    }

    @Test
    fun `returns structured 400 when request type is missing`() {
        val handler = GameServiceLambda(
            playerStore = InMemoryPlayerStore(),
            newPlayerId = { "player-any" },
            gameStore = InMemoryGameStore(),
        )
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

private fun testMapConfig() = MapConfig(
    width = 100.0,
    height = 100.0,
    countries = listOf(
        MapCountryConfig(
            id = "a",
            name = "A",
            path = "",
            connectedCountries = listOf("b", "f"),
        ),
        MapCountryConfig(
            id = "b",
            name = "B",
            path = "",
            connectedCountries = listOf("a", "c"),
        ),
        MapCountryConfig(
            id = "c",
            name = "C",
            path = "",
            connectedCountries = listOf("b", "d"),
        ),
        MapCountryConfig(
            id = "d",
            name = "D",
            path = "",
            connectedCountries = listOf("c", "e"),
        ),
        MapCountryConfig(
            id = "e",
            name = "E",
            path = "",
            connectedCountries = listOf("d", "f"),
        ),
        MapCountryConfig(
            id = "f",
            name = "F",
            path = "",
            connectedCountries = listOf("e", "a"),
        ),
    ),
)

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

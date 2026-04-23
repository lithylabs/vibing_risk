package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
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
    fun `create join and submit action requests return real responses`() {
        val createResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.CreateGame(
                        playerId = -1,
                        aiCount = 1,
                        mapConfig = testMapConfig(),
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )
        val createResponse = json.decodeFromString(GameServiceResponse.serializer(), createResult.body ?: "")
        assertTrue(createResponse is GameServiceResponse.CreateGame)

        val joinResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.JoinGame(
                        gameId = createResponse.gameId,
                        playerIds = listOf(-1, 0),
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )
        val joinResponse = json.decodeFromString(GameServiceResponse.serializer(), joinResult.body ?: "")
        assertTrue(joinResponse is GameServiceResponse.JoinGame)
        val joinedState = joinResponse.state
        val ownedCountry = joinedState.playerSteps.getValue(-1).last().view.map.entries.first { (_, country) ->
            country.ownerId == -1
        }.key

        val submitResult = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.SubmitAction(
                        gameId = createResponse.gameId,
                        viewerPlayerId = -1,
                        action = GameAction.AdjustDraftTroops(
                            actionIndex = joinedState.playerSteps.getValue(-1).last().action.actionIndex + 1,
                            country = ownedCountry,
                            numberTroops = 1,
                            playerId = -1,
                        ),
                    ),
                )
            ),
            context = GameServiceTestContext(),
        )
        val submitResponse = json.decodeFromString(GameServiceResponse.serializer(), submitResult.body ?: "")

        assertEquals(200, createResult.statusCode)
        assertEquals(200, joinResult.statusCode)
        assertEquals(200, submitResult.statusCode)
        assertTrue(submitResponse is GameServiceResponse.SubmitAction)
        assertNotNull(submitResponse.playerStep)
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

private fun testMapConfig() = MapConfig(
    width = 100.0,
    height = 100.0,
    countries = listOf(
        MapCountryConfig(
            id = "a",
            name = "A",
            path = "",
            connectedCountries = listOf("b"),
        ),
        MapCountryConfig(
            id = "b",
            name = "B",
            path = "",
            connectedCountries = listOf("a"),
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

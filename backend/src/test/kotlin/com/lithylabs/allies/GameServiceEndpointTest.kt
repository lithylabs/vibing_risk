package com.lithylabs.allies

import com.lithylabs.allies.shared.service.*
import kotlinx.serialization.json.*
import kotlin.test.*

class GameServiceEndpointTest {
    private val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }

    @Test
    fun `successful request returns response and info log`() {
        val logger = RecordingGameRequestLogger()
        val endpoint = endpoint(logger = logger)

        val response = endpoint.handle(
            GameEndpointRequest(
                body = json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.Login(username = "Jeffrey"),
                ),
                method = "POST",
                path = "/game",
                requestId = "request-1",
            )
        )

        assertEquals(200, response.statusCode)
        assertEquals("*", response.headers["Access-Control-Allow-Origin"])
        assertTrue(json.decodeFromString(GameServiceResponse.serializer(), response.body) is GameServiceResponse.Login)
        assertEquals(1, logger.infoMessages.size)
        assertTrue(logger.infoMessages.single().contains("requestId=request-1"))
        assertTrue(logger.infoMessages.single().contains("requestType=Login"))
    }

    @Test
    fun `user error returns structured response and warn log`() {
        val logger = RecordingGameRequestLogger()
        val endpoint = endpoint(logger = logger)

        val response = endpoint.handle(
            GameEndpointRequest(
                body = """{"username":"Jeffrey"}""",
                method = "POST",
                path = "/game",
                requestId = "request-2",
            )
        )

        val body = json.parseToJsonElement(response.body).jsonObject
        assertEquals(460, response.statusCode)
        assertEquals("request_type_missing", body.getValue("error").jsonPrimitive.content)
        assertEquals("type", body.getValue("expectedTypeField").jsonPrimitive.content)
        assertEquals("login", body.getValue("example").jsonObject.getValue("type").jsonPrimitive.content)
        assertEquals(1, logger.warnMessages.size)
        assertTrue(logger.warnMessages.single().contains("status=460"))
        assertTrue(logger.warnMessages.single().contains("error=request_type_missing"))
    }

    @Test
    fun `server error returns structured response and error log`() {
        val logger = RecordingGameRequestLogger()
        val endpoint = GameServiceEndpoint(
            gameService = GameService(
                playerStore = ThrowingPlayerStore,
                gameStore = InMemoryGameStore(),
                gameSetupStore = InMemoryGameSetupStore(),
            ),
            logger = logger,
            nowMillis = constantClock(),
        )

        val response = endpoint.handle(
            GameEndpointRequest(
                body = json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.Login(username = "Jeffrey"),
                ),
                method = "POST",
                path = "/game",
                requestId = "request-3",
            )
        )

        val body = json.parseToJsonElement(response.body).jsonObject
        assertEquals(560, response.statusCode)
        assertEquals("internal_server_error", body.getValue("error").jsonPrimitive.content)
        assertEquals("Request failed.", body.getValue("message").jsonPrimitive.content)
        assertEquals(1, logger.errorMessages.size)
        assertTrue(logger.errorMessages.single().first.contains("status=560"))
        assertEquals("boom", logger.errorMessages.single().second?.message)
    }

    @Test
    fun `options request returns cors response and info log`() {
        val logger = RecordingGameRequestLogger()
        val endpoint = endpoint(logger = logger)

        val response = endpoint.handle(
            GameEndpointRequest(
                body = null,
                method = "OPTIONS",
                path = "/game",
                requestId = "request-4",
            )
        )

        assertEquals(200, response.statusCode)
        assertEquals("", response.body)
        assertEquals("OPTIONS,POST", response.headers["Access-Control-Allow-Methods"])
        assertEquals(1, logger.infoMessages.size)
        assertTrue(logger.infoMessages.single().contains("method=OPTIONS"))
    }

    private fun endpoint(logger: RecordingGameRequestLogger): GameServiceEndpoint =
        GameServiceEndpoint(
            gameService = GameService(
                playerStore = InMemoryPlayerStore(),
                gameStore = InMemoryGameStore(),
                gameSetupStore = InMemoryGameSetupStore(),
            ),
            logger = logger,
            nowMillis = constantClock(),
        )

    private fun constantClock(): () -> Long {
        var now = 1_000L
        return {
            now += 5L
            now
        }
    }
}

private class RecordingGameRequestLogger : GameRequestLogger {
    val infoMessages = mutableListOf<String>()
    val warnMessages = mutableListOf<String>()
    val errorMessages = mutableListOf<Pair<String, Throwable?>>()

    override fun info(message: String) {
        infoMessages += message
    }

    override fun warn(message: String) {
        warnMessages += message
    }

    override fun error(message: String, error: Throwable?) {
        errorMessages += message to error
    }
}

private object ThrowingPlayerStore : PlayerStore {
    override fun getPlayer(playerId: String): PlayerEntity =
        error("boom")

    override fun getPlayerByName(name: String): PlayerEntity =
        error("boom")

    override fun storePlayer(player: PlayerEntity) =
        error("boom")
}


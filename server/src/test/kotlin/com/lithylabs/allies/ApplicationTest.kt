package com.lithylabs.allies

import com.lithylabs.allies.shared.service.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import kotlin.test.*

class ApplicationTest {
    private val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }

    @Test
    fun testRoot() = testApplication {
        application {
            module()
        }
        val response = client.get("/")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("Allies server", response.bodyAsText())
    }

    @Test
    fun gameRouteHandlesLoginRequest() = testApplication {
        application {
            module(
                GameServiceEndpoint(
                    gameService = GameService(
                        playerStore = InMemoryPlayerStore(),
                        gameStore = InMemoryGameStore(),
                        gameSetupStore = InMemoryGameSetupStore(),
                    ),
                    logger = NoOpGameRequestLogger,
                )
            )
        }

        val response = client.post("/game") {
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.Login(username = "Jeffrey"),
                )
            )
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val loginResponse = json.decodeFromString(
            GameServiceResponse.serializer(),
            response.bodyAsText(),
        ) as GameServiceResponse.Login
        assertTrue(loginResponse.playerId.isNotBlank())
    }
}

private object NoOpGameRequestLogger : GameRequestLogger {
    override fun info(message: String) = Unit
    override fun warn(message: String) = Unit
    override fun error(message: String, error: Throwable?) = Unit
}

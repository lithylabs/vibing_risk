package com.lithylabs.allies.remote

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.*

class HttpGameApi(
    private val baseUrl: String = ComposeConfig().gameApiBaseUrl,
    private val client: HttpClient = defaultClient(),
) : GameApi {
    private val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }

    private suspend inline fun <reified Response> postGameRequest(request: GameServiceRequest): Response {
        val requestBody = json.encodeToString(GameServiceRequest.serializer(), request)
        val response = client.post(baseUrl) {
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }
        if (response.status.value >= 500) {
            // TODO Error Handling: surface backend failures to the UI.
            println("Game API request failed with ${response.status}: $requestBody")
            val responseBody = response.bodyAsText()
            if (responseBody.isNotBlank()) {
                println("Game API response body: $responseBody")
            }
            error("Game API request failed with ${response.status}")
        }
        return response.body<Response>()
    }

    override suspend fun login(username: String): String =
        postGameRequest<GameServiceResponse.Login>(
            GameServiceRequest.Login(username = username)
        ).playerId

    override suspend fun playRemote(playerId: String): GameSetup =
        postGameRequest<GameServiceResponse.PlayRemote>(
            GameServiceRequest.PlayRemote(
                playerId = playerId,
            )
        ).setup

    override suspend fun checkRemotePlayStatus(
        setupId: String,
        playerId: String,
    ): GameSetup =
        postGameRequest<GameServiceResponse.CheckRemotePlayStatus>(
            GameServiceRequest.CheckRemotePlayStatus(
                setupId = setupId,
                playerId = playerId,
            )
        ).setup

    override suspend fun playCancel(
        setupId: String,
        playerId: String,
    ): PlayCancelResult =
        postGameRequest<GameServiceResponse.PlayCancel>(
            GameServiceRequest.PlayCancel(
                setupId = setupId,
                playerId = playerId,
            )
        ).result

    override suspend fun joinGame(
        gameId: String,
        playerId: String,
    ): JoinedGameState =
        postGameRequest<GameServiceResponse.JoinGame>(
            GameServiceRequest.JoinGame(
                gameId = gameId,
                playerId = playerId,
            )
        ).state

    override suspend fun leaveGame(
        gameId: String,
        playerIds: List<String>,
    ) {
        postGameRequest<GameServiceResponse.LeaveGame>(
            GameServiceRequest.LeaveGame(
                gameId = gameId,
                playerIds = playerIds,
            )
        )
    }

    override suspend fun submitAction(
        gameId: String,
        viewerPlayerId: String,
        action: GameAction,
    ): SubmitActionResponse =
        postGameRequest<GameServiceResponse.SubmitAction>(
            GameServiceRequest.SubmitAction(
                gameId = gameId,
                viewerPlayerId = viewerPlayerId,
                action = action,
            )
        ).result

    override suspend fun getGameUpdates(
        gameId: String,
        playerId: String,
        afterActionIndex: Int,
    ): PlayerGameUpdate =
        postGameRequest<GameServiceResponse.GetGameUpdates>(
            GameServiceRequest.GetGameUpdates(
                gameId = gameId,
                playerId = playerId,
                afterActionIndex = afterActionIndex,
            )
        ).update

    companion object {
        private fun defaultClient(): HttpClient =
            HttpClient {
                install(ContentNegotiation) {
                    json(
                        Json {
                            ignoreUnknownKeys = true
                            classDiscriminator = "type"
                        }
                    )
                }
            }
    }
}

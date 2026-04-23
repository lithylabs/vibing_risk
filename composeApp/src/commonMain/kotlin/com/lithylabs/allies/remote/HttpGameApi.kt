package com.lithylabs.allies.remote

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.*

class HttpGameApi(
    private val baseUrl: String = "http://localhost:3000",
    private val client: HttpClient = defaultClient(),
) : GameApi {
    private val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }

    override suspend fun login(username: String): Int =
        client.post("$baseUrl/game") {
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    GameServiceRequest.serializer(),
                    GameServiceRequest.Login(username = username),
                )
            )
        }.body<GameServiceResponse.Login>().playerId

    override suspend fun createGame(
        playerId: Int,
        aiCount: Int,
        mapConfig: MapConfig,
    ): String =
        throw UnsupportedOperationException("HttpGameApi.createGame is not implemented")

    override suspend fun joinGame(
        gameId: String,
        playerIds: List<Int>,
    ): JoinedGameState =
        throw UnsupportedOperationException("HttpGameApi.joinGame is not implemented")

    override suspend fun leaveGame(
        gameId: String,
        playerIds: List<Int>,
    ) {
        throw UnsupportedOperationException("HttpGameApi.leaveGame is not implemented")
    }

    override suspend fun submitAction(
        gameId: String,
        viewerPlayerId: Int,
        action: GameAction,
    ): GameViewStep =
        throw UnsupportedOperationException("HttpGameApi.submitAction is not implemented")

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

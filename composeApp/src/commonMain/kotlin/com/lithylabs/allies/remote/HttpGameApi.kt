package com.lithylabs.allies.remote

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
) {
    private val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }

    suspend fun login(request: GameServiceRequest.Login): GameServiceResponse.Login =
        client.post("$baseUrl/game") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(GameServiceRequest.serializer(), request))
        }.body<GameServiceResponse.Login>()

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

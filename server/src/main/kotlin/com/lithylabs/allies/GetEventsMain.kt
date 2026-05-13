package com.lithylabs.allies

import com.lithylabs.allies.shared.service.*
import kotlinx.serialization.json.*
import java.net.*
import java.net.http.*

fun main(args: Array<String>) {
    val config = GetEventsConfig.from(args)
    val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }
    val requestBody = json.encodeToString(
        GameServiceRequest.serializer(),
        GameServiceRequest.GetGameUpdates(
            gameId = config.gameId,
            playerId = config.playerId,
            afterActionIndex = config.afterActionIndex,
        ),
    )
    val response = HttpClient.newHttpClient().send(
        HttpRequest.newBuilder()
            .uri(URI.create("${config.baseUrl.trimEnd('/')}/game"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(requestBody))
            .build(),
        HttpResponse.BodyHandlers.ofString(),
    )

    if (response.statusCode() !in 200..299) {
        error("getEvents failed with HTTP ${response.statusCode()}: ${response.body()}")
    }

    val getEvents = json.decodeFromString(
        GameServiceResponse.serializer(),
        response.body(),
    ) as GameServiceResponse.GetGameUpdates

    println("Received ${getEvents.update.actions.size} action update(s).")
    getEvents.update.actions.forEach { action ->
        println("${action.actionIndex}: $action")
    }
}

private data class GetEventsConfig(
    val baseUrl: String,
    val gameId: String,
    val playerId: String,
    val afterActionIndex: Int,
) {
    companion object {
        fun from(args: Array<String>): GetEventsConfig {
            require(args.size in 3..4) {
                "Usage: getEvents <gameId> <playerId> <afterActionIndex> [baseUrl]"
            }
            return GetEventsConfig(
                gameId = args[0],
                playerId = args[1],
                afterActionIndex = args[2].toInt(),
                baseUrl = args.getOrNull(3) ?: "http://localhost:3000",
            )
        }
    }
}

package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlinx.serialization.*

@Serializable
sealed class GameServiceResponse {
    @Serializable
    @SerialName("login")
    data class Login(
        val playerId: Int,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("createGame")
    data class CreateGame(
        val gameId: String,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("joinGame")
    data class JoinGame(
        val state: JoinedGameState,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("leaveGame")
    data class LeaveGame(
        val status: String,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("submitAction")
    data class SubmitAction(
        val playerStep: GameViewStep,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("getEvents")
    data class GetEvents(
        val events: List<GameViewStep>,
    ) : GameServiceResponse()
}

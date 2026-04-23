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
        val accepted: Boolean,
        val playerStep: GameViewStep? = null,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("createGameStub")
    data class CreateGameStub(
        val status: String,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("joinGameStub")
    data class JoinGameStub(
        val status: String,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("leaveGameStub")
    data class LeaveGameStub(
        val status: String,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("submitActionStub")
    data class SubmitActionStub(
        val status: String,
    ) : GameServiceResponse()
}

package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import kotlinx.serialization.*

@Serializable
sealed class GameServiceResponse {
    @Serializable
    @SerialName("login")
    data class Login(
        val playerId: String,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("playRemote")
    data class PlayRemote(
        val setup: GameSetup,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("checkRemotePlayStatus")
    data class CheckRemotePlayStatus(
        val setup: GameSetup,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("playCancel")
    data class PlayCancel(
        val result: PlayCancelResult,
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
        val result: SubmitActionResponse,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("getGameUpdates")
    data class GetGameUpdates(
        val update: PlayerGameUpdate,
    ) : GameServiceResponse()
}

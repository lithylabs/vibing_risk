package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlinx.serialization.*

@Serializable
sealed class GameServiceRequest {
    @Serializable
    @SerialName("login")
    data class Login(
        val username: String,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("playRemote")
    data class PlayRemote(
        val playerId: String,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("checkRemotePlayStatus")
    data class CheckRemotePlayStatus(
        val setupId: String,
        val playerId: String,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("playCancel")
    data class PlayCancel(
        val setupId: String,
        val playerId: String,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("joinGame")
    data class JoinGame(
        val gameId: String,
        val playerId: String,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("leaveGame")
    data class LeaveGame(
        val gameId: String,
        val playerIds: List<String>,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("submitAction")
    data class SubmitAction(
        val gameId: String,
        val viewerPlayerId: String,
        val action: GameAction,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("getGameUpdates")
    data class GetGameUpdates(
        val gameId: String,
        val playerId: String,
        val afterActionIndex: Int,
    ) : GameServiceRequest()
}

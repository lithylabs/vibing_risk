package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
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
        val playerId: Int,
        val mapConfig: MapConfig,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("checkRemotePlayStatus")
    data class CheckRemotePlayStatus(
        val setupId: String,
        val playerId: Int,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("playCancel")
    data class PlayCancel(
        val setupId: String,
        val playerId: Int,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("createGame")
    data class CreateGame(
        val playerId: Int,
        val aiCount: Int,
        val mapConfig: MapConfig,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("joinGame")
    data class JoinGame(
        val gameId: String,
        val playerIds: List<Int>,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("leaveGame")
    data class LeaveGame(
        val gameId: String,
        val playerIds: List<Int>,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("submitAction")
    data class SubmitAction(
        val gameId: String,
        val viewerPlayerId: Int,
        val action: GameAction,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("getEvents")
    data class GetEvents(
        val gameId: String,
        val playerId: Int,
    ) : GameServiceRequest()
}

package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.game.host.*
import kotlinx.serialization.*

@Serializable
sealed class GameServiceResponse {
    @Serializable
    @SerialName("createAiGame")
    data class CreateAiGame(
        val bootstrap: RemoteGameBootstrap,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("submitAction")
    data class SubmitAction(
        val result: GameActionResult,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("createAiGameStub")
    data class CreateAiGameStub(
        val status: String,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("submitActionStub")
    data class SubmitActionStub(
        val status: String,
    ) : GameServiceResponse()

    @Serializable
    @SerialName("subscribe")
    data class Subscribe(
        val status: String,
    ) : GameServiceResponse()
}

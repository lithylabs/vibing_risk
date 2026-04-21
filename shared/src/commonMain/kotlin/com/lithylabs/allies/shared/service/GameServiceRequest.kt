package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.game.model.*
import kotlinx.serialization.*

@Serializable
sealed class GameServiceRequest {
    @Serializable
    @SerialName("createAiGame")
    data class CreateAiGame(
        val aiCount: Int,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("submitAction")
    data class SubmitAction(
        val gameId: String,
        val action: GameAction,
    ) : GameServiceRequest()

    @Serializable
    @SerialName("subscribe")
    data object Subscribe : GameServiceRequest()
}

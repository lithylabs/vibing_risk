package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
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

package com.lithylabs.allies.shared.feature.game.domain.state

import kotlinx.serialization.*

@Serializable
enum class PlayerType {
    Human,
    AI,
}

@Serializable
data class PlayerState(
    val id: Int,
    val colorPaletteIndex: Int,
    val controller: PlayerController = PlayerController.Human,
    val playerType: PlayerType = when (controller) {
        PlayerController.Human -> PlayerType.Human
        PlayerController.RandomAi -> PlayerType.AI
    },
)

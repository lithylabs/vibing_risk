package com.lithylabs.allies.game

enum class PlayerType {
    Human,
    AI,
}

data class PlayerState(
    val id: Int,
    val colorPaletteIndex: Int,
    val controller: PlayerController = PlayerController.Human,
    val playerType: PlayerType = when (controller) {
        PlayerController.Human -> PlayerType.Human
        PlayerController.RandomAi -> PlayerType.AI
    },
)

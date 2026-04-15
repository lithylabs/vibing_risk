package com.lithylabs.allies.game

data class PlayerState(
    val id: Int,
    val colorPaletteIndex: Int,
    val controller: PlayerController = PlayerController.Human,
)

package com.lithylabs.allies.game

data class PlayerState(
    val id: Int,
    val colorArgb: Int,
    val controller: PlayerController = PlayerController.Human,
)

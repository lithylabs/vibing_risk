package com.lithylabs.allies.shared.feature.game.domain.state

data class PlayerView(
    val id: Int,
    val colorPaletteIndex: Int,
    val playerType: PlayerType,
    val cardCount: Int,
)
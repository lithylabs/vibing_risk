package com.lithylabs.allies.shared.game.model.view

import com.lithylabs.allies.shared.game.model.player.*

data class PlayerView(
    val id: Int,
    val colorPaletteIndex: Int,
    val playerType: PlayerType,
    val cardCount: Int,
)

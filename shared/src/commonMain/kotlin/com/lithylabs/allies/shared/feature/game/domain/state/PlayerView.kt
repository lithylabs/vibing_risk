package com.lithylabs.allies.shared.feature.game.domain.state

import kotlinx.serialization.*

@Serializable
data class PlayerView(
    val id: Int,
    val colorPaletteIndex: Int,
    val playerType: PlayerType,
    val cardCount: Int,
)

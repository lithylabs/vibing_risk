package com.lithylabs.allies.shared.feature.game.domain.state

import kotlinx.serialization.*

@Serializable
data class PlayerView(
    val id: Int,
    val colorPaletteIndex: Int,
    val controller: PlayerController,
    val cardCount: Int,
    val name: String = "Player ${id + 1}",
)

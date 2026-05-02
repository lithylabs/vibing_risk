package com.lithylabs.allies.shared.feature.game.domain.state

import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import kotlinx.serialization.*

@Serializable
data class PlayerState(
    val id: String,
    val colorPaletteIndex: Int,
    val controller: PlayerController = PlayerController.Human,
    val name: String = "Player $id",
    val cards: List<RiskCard> = emptyList(),
)

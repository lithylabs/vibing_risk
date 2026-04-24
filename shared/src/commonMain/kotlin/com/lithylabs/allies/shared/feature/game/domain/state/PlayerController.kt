package com.lithylabs.allies.shared.feature.game.domain.state

import kotlinx.serialization.*

@Serializable
enum class PlayerController {
    Human,
    RandomAi,
}

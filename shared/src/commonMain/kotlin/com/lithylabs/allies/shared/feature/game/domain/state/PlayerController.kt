package com.lithylabs.allies.shared.feature.game.domain.state

import kotlinx.serialization.*

@Serializable
enum class PlayerController {
    Human,
    RandomAi,
}

val PlayerController.displayName: String
    get() = when (this) {
        PlayerController.Human -> "Human"
        PlayerController.RandomAi -> "Random AI"
    }

val PlayerController.isHuman: Boolean
    get() = this == PlayerController.Human

val PlayerController.isAi: Boolean
    get() = !isHuman

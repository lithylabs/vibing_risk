package com.lithylabs.allies.shared.feature.game.domain.state

import kotlinx.serialization.*

@Serializable
enum class TurnPhase {
    Draft,
    Attack,
    Fortify,
}

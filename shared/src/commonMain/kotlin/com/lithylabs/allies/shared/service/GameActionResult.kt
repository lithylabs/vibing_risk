package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlinx.serialization.*

@Serializable
sealed interface GameActionResult {
    @Serializable
    data class Accepted(
        val resolvedAction: GameAction?,
    ) : GameActionResult

    @Serializable
    data class Rejected(
        val reason: String,
    ) : GameActionResult
}

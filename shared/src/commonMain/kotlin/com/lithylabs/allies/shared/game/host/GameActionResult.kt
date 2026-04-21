package com.lithylabs.allies.shared.game.host

import com.lithylabs.allies.shared.game.model.*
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

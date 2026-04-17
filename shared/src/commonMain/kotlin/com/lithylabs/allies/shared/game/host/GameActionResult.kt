package com.lithylabs.allies.shared.game.host

import com.lithylabs.allies.shared.game.model.*


sealed interface GameActionResult {
    data class Accepted(
        val resolvedAction: GameAction?,
    ) : GameActionResult

    data class Rejected(
        val reason: String,
    ) : GameActionResult
}

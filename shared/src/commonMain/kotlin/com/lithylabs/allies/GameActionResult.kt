package com.lithylabs.allies

import com.lithylabs.allies.game.*

sealed interface GameActionResult {
    data class Accepted(
        val gameState: GameState,
        val resolvedAction: GameAction?,
    ) : GameActionResult

    data class Rejected(
        val reason: String,
        val gameState: GameState,
    ) : GameActionResult
}

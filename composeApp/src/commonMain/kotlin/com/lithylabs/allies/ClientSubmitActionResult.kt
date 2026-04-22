package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*

sealed interface ClientSubmitActionResult {
    data class Accepted(
        val resolvedAction: GameAction?,
        val wasReconciled: Boolean = false,
    ) : ClientSubmitActionResult

    data class Rejected(
        val reason: String,
    ) : ClientSubmitActionResult
}

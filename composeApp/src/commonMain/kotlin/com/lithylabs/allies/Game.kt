package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*

interface Game {
    val gameId: String
    val requiresReadyHandoff: Boolean

    fun activeSessionController(): PlayerSessionController
    fun sessionFor(playerId: Int): PlayerSessionController
    fun submitAction(action: GameAction): GameActionResult
    fun clearHandoff()
    fun setActiveSessionListener(listener: (PlayerSessionController) -> Unit)
    fun setHandoffListener(listener: (HandoffState?) -> Unit)
}

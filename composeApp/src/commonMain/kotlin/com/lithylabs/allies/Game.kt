package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.flow.*

interface Game {
    val gameId: String
    val activeSession: StateFlow<GameSession>
    val handoffState: StateFlow<HandoffState?>
    val requiresReadyHandoff: Boolean

    fun sessionFor(playerId: Int): GameSession
    fun submitAction(action: GameAction): GameActionResult
    fun clearHandoff()
}

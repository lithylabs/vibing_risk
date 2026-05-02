package com.lithylabs.allies

import com.lithylabs.allies.local.eventbus.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*

interface ClientGameService {
    val playerId: String
    val eventBus: GameEventBus
    suspend fun joinGame(
        gameId: String,
        playerId: String,
    ): JoinedGameState
    suspend fun leaveGame(gameId: String, playerIds: List<String>)
    suspend fun submitAction(gameId: String, action: GameAction): GameAction?
}

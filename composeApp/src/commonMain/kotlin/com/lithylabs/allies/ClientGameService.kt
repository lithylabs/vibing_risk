package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*

interface ClientGameService {
    val playerId: Int
    suspend fun joinGame(
        gameId: String,
        playerIds: List<Int>,
        updateListener: UpdateListener,
    ): JoinedGameState
    suspend fun leaveGame(gameId: String, playerIds: List<Int>)
    suspend fun submitAction(gameId: String, action: GameAction): GameAction?
}

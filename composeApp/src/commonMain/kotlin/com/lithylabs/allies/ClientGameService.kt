package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*

interface ClientGameService {
    val playerId: Int
    fun addPlayerTurnListener(listener: PlayerTurnListener): EventSubscription
    fun addGameNotificationListener(listener: GameNotificationListener): EventSubscription
    suspend fun joinGame(
        gameId: String,
        playerId: Int,
        updateListener: PlayerUpdateListener,
    ): JoinedGameState
    suspend fun leaveGame(gameId: String, playerIds: List<Int>)
    suspend fun submitAction(gameId: String, action: GameAction): GameAction?
}

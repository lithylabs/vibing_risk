package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.flow.*

interface GameSession {
    val playerId: Int
    val actions: StateFlow<List<GameAction>>
    val lastSeenActionIndex: Int

    fun submitAction(action: GameAction): GameActionResult
    fun markSeen(actionIndex: Int)
}

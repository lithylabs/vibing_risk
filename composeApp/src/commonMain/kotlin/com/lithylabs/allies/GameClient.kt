package com.lithylabs.allies

import com.lithylabs.allies.local.eventbus.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*

/**
 * UI-facing client boundary for playing a game.
 *
 * Implementations decide whether requests are handled in process or over the network.
 */
interface GameClient {
    val playerId: String
    val eventBus: GameEventBus
    fun gameViewList(playerId: String): GameViewList
    fun actions(playerId: String): List<GameAction>
    fun displayedView(playerId: String): GameView
    fun displayedActionIndex(playerId: String): Int
    fun latestActionIndex(playerId: String): Int
    fun viewChangedVersion(playerId: String): Int
    fun setDisplayActionIndex(playerId: String, actionIndex: Int): Boolean
    suspend fun joinGame(
        gameId: String,
        playerId: String,
    ): JoinedGameState
    suspend fun leaveGame(gameId: String, playerIds: List<String>)
    suspend fun submitAction(gameId: String, action: GameAction): GameAction?
}

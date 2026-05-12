package com.lithylabs.allies

import com.lithylabs.allies.local.eventbus.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * UI-facing client boundary for playing a game.
 *
 * Implementations decide whether requests are handled in process or over the network.
 */
interface GameClient {
    val playerId: String
    val eventBus: GameEventBus
    fun gameViewList(playerId: String): GameViewList
    fun mapConfig(playerId: String): MapConfig
    fun actions(playerId: String): List<GameAction>
    fun authoritativeGameView(playerId: String): GameView
    fun getGameView(playerId: String, actionIndex: Int): GameView?
    fun latestActionIndex(playerId: String): Int
    fun viewChangedVersion(playerId: String): Int
    suspend fun joinGame(
        gameId: String,
        playerId: String,
    )
    suspend fun leaveGame(gameId: String, playerIds: List<String>)
    suspend fun submitAction(gameId: String, action: GameAction): GameAction?
}

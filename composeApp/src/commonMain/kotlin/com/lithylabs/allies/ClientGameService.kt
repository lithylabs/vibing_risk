package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*

interface ClientGameService {
    val playerId: Int

    fun createGame(
        playerId: Int,
        numberAis: Int,
        mapConfig: MapConfig = DefaultMapConfig.value,
    ): String
    fun joinGame(
        gameId: String,
        playerIds: List<Int>,
        updateListener: UpdateListener,
    ): JoinedGameState
    fun leaveGame(gameId: String, playerIds: List<Int>)
    fun submitAction(gameId: String, action: GameAction): ClientSubmitActionResult
}

package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*

interface GameApi {
    suspend fun login(username: String): Int
    suspend fun playRemote(
        playerId: Int,
        mapConfig: MapConfig,
    ): GameSetup
    suspend fun checkRemotePlayStatus(
        setupId: String,
        playerId: Int,
    ): GameSetup
    suspend fun playCancel(
        setupId: String,
        playerId: Int,
    ): PlayCancelResult
    suspend fun createGame(
        playerId: Int,
        aiCount: Int,
        mapConfig: MapConfig,
    ): String
    suspend fun joinGame(
        gameId: String,
        playerIds: List<Int>,
    ): JoinedGameState
    suspend fun leaveGame(
        gameId: String,
        playerIds: List<Int>,
    )
    suspend fun submitAction(
        gameId: String,
        viewerPlayerId: Int,
        action: GameAction,
    ): GameViewStep
    suspend fun getEvents(
        gameId: String,
        playerId: Int,
    ): List<GameViewStep>
}

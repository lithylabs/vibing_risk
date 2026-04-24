package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*

interface GameApi {
    suspend fun login(username: String): String
    suspend fun playRemote(
        playerId: String,
        mapConfig: MapConfig,
    ): GameSetup
    suspend fun checkRemotePlayStatus(
        setupId: String,
        playerId: String,
    ): GameSetup
    suspend fun playCancel(
        setupId: String,
        playerId: String,
    ): PlayCancelResult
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

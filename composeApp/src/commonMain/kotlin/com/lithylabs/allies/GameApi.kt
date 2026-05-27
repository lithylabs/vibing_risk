package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*

interface GameApi {
    suspend fun login(username: String): String
    suspend fun playRemote(playerId: String): GameSetup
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
        playerId: String,
    ): JoinedGameState
    suspend fun leaveGame(
        gameId: String,
        playerIds: List<String>,
    )
    suspend fun submitAction(
        gameId: String,
        viewerPlayerId: String,
        action: GameAction,
    ): SubmitActionResponse
    suspend fun getGameUpdates(
        gameId: String,
        playerId: String,
        afterActionIndex: Int,
    ): PlayerGameUpdate
}

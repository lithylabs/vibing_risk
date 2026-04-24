package com.lithylabs.allies.remote

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*

class SimulatedGameApi(
    private val lambda: SimulatedGameServiceLambda,
) : GameApi {
    override suspend fun login(username: String): Int =
        (lambda.handleRequest(GameServiceRequest.Login(username = username)) as? GameServiceResponse.Login)
            ?.playerId
            ?: error("Missing Login response.")

    override suspend fun playRemote(
        playerId: Int,
        mapConfig: MapConfig,
    ): GameSetup =
        (lambda.handleRequest(
            GameServiceRequest.PlayRemote(
                playerId = playerId,
                mapConfig = mapConfig,
            )
        ) as? GameServiceResponse.PlayRemote)
            ?.setup
            ?: error("Missing PlayRemote response.")

    override suspend fun checkRemotePlayStatus(
        setupId: String,
        playerId: Int,
    ): GameSetup =
        (lambda.handleRequest(
            GameServiceRequest.CheckRemotePlayStatus(
                setupId = setupId,
                playerId = playerId,
            )
        ) as? GameServiceResponse.CheckRemotePlayStatus)
            ?.setup
            ?: error("Missing CheckRemotePlayStatus response.")

    override suspend fun playCancel(
        setupId: String,
        playerId: Int,
    ): PlayCancelResult =
        (lambda.handleRequest(
            GameServiceRequest.PlayCancel(
                setupId = setupId,
                playerId = playerId,
            )
        ) as? GameServiceResponse.PlayCancel)
            ?.result
            ?: error("Missing PlayCancel response.")

    override suspend fun createGame(
        playerId: Int,
        aiCount: Int,
        mapConfig: MapConfig,
    ): String =
        (lambda.handleRequest(
            GameServiceRequest.CreateGame(
                playerId = playerId,
                aiCount = aiCount,
                mapConfig = mapConfig,
            )
        ) as? GameServiceResponse.CreateGame)
            ?.gameId
            ?: error("Missing CreateGame response.")

    override suspend fun joinGame(
        gameId: String,
        playerIds: List<Int>,
    ): JoinedGameState =
        (lambda.handleRequest(
            GameServiceRequest.JoinGame(
                gameId = gameId,
                playerIds = playerIds,
            )
        ) as? GameServiceResponse.JoinGame)
            ?.state
            ?: error("Missing JoinGame response.")

    override suspend fun leaveGame(
        gameId: String,
        playerIds: List<Int>,
    ) {
        lambda.handleRequest(
            GameServiceRequest.LeaveGame(
                gameId = gameId,
                playerIds = playerIds,
            )
        ) as? GameServiceResponse.LeaveGame
            ?: error("Missing LeaveGame response.")
    }

    override suspend fun submitAction(
        gameId: String,
        viewerPlayerId: Int,
        action: GameAction,
    ): GameViewStep =
        (lambda.handleRequest(
            GameServiceRequest.SubmitAction(
                gameId = gameId,
                viewerPlayerId = viewerPlayerId,
                action = action,
            )
        ) as? GameServiceResponse.SubmitAction)
            ?.playerStep
            ?: error("Missing SubmitAction response.")

    override suspend fun getEvents(
        gameId: String,
        playerId: Int,
    ): List<GameViewStep> =
        (lambda.handleRequest(
            GameServiceRequest.GetEvents(
                gameId = gameId,
                playerId = playerId,
            )
        ) as? GameServiceResponse.GetEvents)
            ?.events
            ?: error("Missing GetEvents response.")
}

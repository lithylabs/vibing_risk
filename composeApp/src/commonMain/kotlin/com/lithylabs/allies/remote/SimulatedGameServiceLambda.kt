package com.lithylabs.allies.remote

import com.lithylabs.allies.local.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*

class SimulatedGameServiceLambda(
    private val mapConfig: MapConfig,
    private val updateSubscriptionHub: UpdateSubscriptionHub,
) {
    private val gameStore = InMemoryGameStore()
    private val commandService = GameService(
        gameStore = gameStore,
        updateSubscriptionHub = updateSubscriptionHub,
        mapConfig = mapConfig,
    )
    private var nextGameId = 1

    fun handleRequest(request: GameServiceRequest): GameServiceResponse =
        when (request) {
            is GameServiceRequest.CreateGame -> GameServiceResponse.CreateGame(
                gameId = createGame(request),
            )

            is GameServiceRequest.JoinGame -> GameServiceResponse.JoinGame(
                state = joinGame(request),
            )

            is GameServiceRequest.LeaveGame -> GameServiceResponse.LeaveGame(
                status = leaveGame(request),
            )

            is GameServiceRequest.SubmitAction -> GameServiceResponse.SubmitAction(
                accepted = submitAction(request),
            )
        }

    private fun createGame(request: GameServiceRequest.CreateGame): String {
        val playerIds = listOf(request.playerId) + generateAiPlayerIds(
            localPlayerId = request.playerId,
            aiCount = request.aiCount,
        )
        val playerControllers = playerIds.associateWith { playerId ->
            if (playerId == request.playerId) PlayerController.Human else PlayerController.RandomAi
        }
        val gameId = "remote-${nextGameId++}"
        commandService.createGame(
            gameId = gameId,
            playerIds = playerIds,
            playerControllers = playerControllers,
        )
        return gameId
    }

    private fun joinGame(request: GameServiceRequest.JoinGame): JoinedGameState {
        val game = gameStore.getGame(request.gameId)
        return JoinedGameState(
            gameId = request.gameId,
            mapConfig = mapConfig,
            playerSteps = request.playerIds.associateWith { playerId ->
                game.toSteps(playerId)
            },
            activePlayerId = game.gameState.currentPlayerId,
        )
    }

    private fun leaveGame(request: GameServiceRequest.LeaveGame): String = "left:${request.gameId}"

    private fun submitAction(request: GameServiceRequest.SubmitAction): Boolean =
        commandService.submitAction(request.gameId, request.action) is GameActionResult.Accepted

    private fun generateAiPlayerIds(
        localPlayerId: Int,
        aiCount: Int,
    ): List<Int> = buildList {
        var nextPlayerId = 0
        repeat(aiCount) {
            while (nextPlayerId == localPlayerId || nextPlayerId in this) {
                nextPlayerId++
            }
            add(nextPlayerId)
            nextPlayerId++
        }
    }
}

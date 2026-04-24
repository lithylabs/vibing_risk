package com.lithylabs.allies.remote

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*

class SimulatedGameServiceLambda(
    private val serverEventBus: ServerEventBus,
) {
    private val loginMgr = LoginMgr()
    private val gameStore = InMemoryGameStore()
    private val commandService = GameService(
        gameStore = gameStore,
        serverEventBus = serverEventBus,
    )
    private var nextGameId = 1

    fun handleRequest(request: GameServiceRequest): GameServiceResponse =
        when (request) {
            is GameServiceRequest.Login -> GameServiceResponse.Login(
                playerId = loginMgr.login(request.username),
            )

            is GameServiceRequest.CreateGame -> GameServiceResponse.CreateGame(
                gameId = createGame(request),
            )

            is GameServiceRequest.JoinGame -> GameServiceResponse.JoinGame(
                state = joinGame(request),
            )

            is GameServiceRequest.LeaveGame -> GameServiceResponse.LeaveGame(
                status = leaveGame(request),
            )

            is GameServiceRequest.SubmitAction -> submitAction(request).let { result ->
                GameServiceResponse.SubmitAction(
                    playerStep = GameViewStep(
                        action = result.actionStep.action,
                        view = GameMgr.convertToView(result.actionStep.gameState, request.viewerPlayerId),
                    ),
                )
            }
            is GameServiceRequest.GetEvents -> GameServiceResponse.GetEvents(
                events = getEvents(request),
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
            mapConfig = request.mapConfig,
        )
        return gameId
    }

    private fun joinGame(request: GameServiceRequest.JoinGame): JoinedGameState {
        val game = gameStore.getGame(request.gameId)
        return JoinedGameState(
            gameId = request.gameId,
            mapConfig = game.mapConfig,
            playerSteps = request.playerIds.associateWith { playerId ->
                game.toSteps(playerId)
            },
            activePlayerId = game.gameState.currentPlayerId,
        )
    }

    private fun leaveGame(request: GameServiceRequest.LeaveGame): String = "left:${request.gameId}"

    private fun submitAction(request: GameServiceRequest.SubmitAction): SubmitActionResult =
        commandService.submitAction(
            gameId = request.gameId,
            action = request.action,
            continueAiTurns = true,
            publishSubmittedSteps = false,
            publishAiSteps = true,
        )

    private fun getEvents(request: GameServiceRequest.GetEvents): List<GameViewStep> =
        (serverEventBus as? PollingServerEventBus)
            ?.getEvents(request.gameId, request.playerId)
            .orEmpty()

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

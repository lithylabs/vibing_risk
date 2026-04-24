package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*

// Transport layer only: map requests to services/managers and map results back to responses.
class GameServiceLambda : SerializableLambda<GameServiceRequest, GameServiceResponse>(
    requestSerializer = GameServiceRequest.serializer(),
    responseSerializer = GameServiceResponse.serializer(),
) {
    private val gameSetupStore: GameSetupStore = InMemoryGameSetupStore()
    private val loginMgr = LoginMgr()
    private val gameStore: GameStore = InMemoryGameStore()
    private val serverEventBus = PollingServerEventBus()
    private val gameService = GameService(
        gameStore = gameStore,
        serverEventBus = serverEventBus,
    )
    private var nextGameId = 1
    private var nextSetupId = 1
    private val setupMgr = SetupMgr(
        gameSetupStore = gameSetupStore,
        loginMgr = loginMgr,
        gameService = gameService,
        currentTimeMillis = { System.currentTimeMillis() },
        nextSetupId = { "setup-${nextSetupId++}" },
        nextGameId = { "remote-${nextGameId++}" },
    )

    override fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        request: GameServiceRequest,
        context: Context,
    ): GameServiceResponse {
        context.logger.log("Handling game service request: ${request::class.simpleName}")

        return when (request) {
            is GameServiceRequest.Login -> GameServiceResponse.Login(
                playerId = loginMgr.login(request.username),
            )
            is GameServiceRequest.PlayRemote -> GameServiceResponse.PlayRemote(
                setup = setupMgr.playRemote(
                    playerId = request.playerId,
                    mapConfig = request.mapConfig,
                ),
            )
            is GameServiceRequest.CheckRemotePlayStatus -> GameServiceResponse.CheckRemotePlayStatus(
                setup = setupMgr.checkRemotePlayStatus(
                    setupId = request.setupId,
                    playerId = request.playerId,
                ),
            )
            is GameServiceRequest.PlayCancel -> GameServiceResponse.PlayCancel(
                result = setupMgr.playCancel(
                    setupId = request.setupId,
                    playerId = request.playerId,
                ),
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
                events = serverEventBus.getEvents(request.gameId, request.playerId),
            )
        }
    }

    private fun createGame(request: GameServiceRequest.CreateGame): String {
        val playerIds = listOf(request.playerId) + generateAiPlayerIds(
            occupiedPlayerIds = setOf(request.playerId),
            aiCount = request.aiCount,
        )
        val playerControllers = playerIds.associateWith { playerId ->
            if (playerId == request.playerId) PlayerController.Human else PlayerController.RandomAi
        }
        val gameId = "remote-${nextGameId++}"
        gameService.createGame(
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
        gameService.submitAction(
            gameId = request.gameId,
            action = request.action,
            continueAiTurns = true,
            publishSubmittedSteps = false,
            publishAiSteps = true,
        )

    private fun generateAiPlayerIds(
        occupiedPlayerIds: Set<Int>,
        aiCount: Int,
    ): List<Int> = buildList {
        var nextPlayerId = 0
        repeat(aiCount) {
            while (nextPlayerId in occupiedPlayerIds || nextPlayerId in this) {
                nextPlayerId++
            }
            add(nextPlayerId)
            nextPlayerId++
        }
    }
}

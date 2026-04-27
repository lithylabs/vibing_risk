package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import java.util.*

// Transport layer only: map requests to services/managers and map results back to responses.
class GameServiceLambda(
    private val currentTimeMillis: () -> Long = { System.currentTimeMillis() },
    private val playerStore: PlayerStore = DynamoPlayerStore(),
    private val newPlayerId: () -> String = { UUID.randomUUID().toString() },
    private val gameStore: GameStore = DynamoGameStore(),
    private val gameSetupStore: GameSetupStore = DynamoGameSetupStore(),
) : SerializableLambda<GameServiceRequest, GameServiceResponse>(
    requestSerializer = GameServiceRequest.serializer(),
    responseSerializer = GameServiceResponse.serializer(),
) {
    private val loginMgr = LoginMgr(
        playerStore = playerStore,
        newPlayerId = newPlayerId,
    )
    private val gameService = GameService(
        gameStore = gameStore,
    )
    private var nextGameId = 1
    private var nextSetupId = 1
    private val setupMgr = SetupMgr(
        gameSetupStore = gameSetupStore,
        loginMgr = loginMgr,
        gameService = gameService,
        defaultMapConfig = DefaultMapConfig.value,
        currentTimeMillis = currentTimeMillis,
        // nextSetupId = { "setup-${nextSetupId++}" },
        // nextGameId = { "remote-${nextGameId++}" },
        nextSetupId = { "setup-${UUID.randomUUID()}" },
        nextGameId = { "remote-${UUID.randomUUID()}" },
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
                events = gameStore.getStepsAfter(
                    gameId = request.gameId,
                    afterActionIndex = request.afterActionIndex,
                ).map(GameStepEntity::step).toViewSteps(request.playerId),
            )
        }
    }

    private fun joinGame(request: GameServiceRequest.JoinGame): JoinedGameState {
        val game = gameStore.getGame(request.gameId)
        val gameSteps = gameStore.getSteps(request.gameId).map(GameStepEntity::step)
        return JoinedGameState(
            gameId = request.gameId,
            mapConfig = DefaultMapConfig.value,
            playerSteps = request.playerIds.associateWith { playerId ->
                gameSteps.toViewSteps(playerId)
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
        )

}

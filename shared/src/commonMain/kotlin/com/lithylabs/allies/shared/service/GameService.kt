package com.lithylabs.allies.shared.service

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

class GameService(
    private val playerStore: PlayerStore,
    private val gameStore: GameStore,
    private val gameSetupStore: GameSetupStore,
) {
    private val loginMgr = LoginMgr(
        playerStore = playerStore,
        newPlayerId = ::randomUuidString,
    )
    private val setupMgr = SetupMgr(
        gameSetupStore = gameSetupStore,
        loginMgr = loginMgr,
        gameService = this,
        defaultMapConfig = DefaultMapConfig.value,
        currentTimeMillis = { currentTimeMillis() },
        nextSetupId = ::randomUuidString,
        nextGameId = ::randomUuidString,
    )

    fun handle(request: GameServiceRequest): GameServiceResponse =
        when (request) {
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

    fun createGame(
        gameId: String,
        players: List<PlayerState>,
        mapConfig: MapConfig,
        initialTroopsPerPlayer: Int = 0,
    ): GameEntity {
        val resolvedInitialTroopsPerPlayer = initialTroopsPerPlayer.takeIf { it > 0 }
            ?: GameLogic.initialTroopsPerPlayer(players.size)
        val random = Random(gameId.hashCode())
        val initialGameState = GameLogic.initializeBoard(
            mapConfig = mapConfig,
            players = players,
            initialTroopsPerPlayer = resolvedInitialTroopsPerPlayer,
            random = random,
        )
        val initialSteps = GameMgr.createGame(initialGameState)
        val game = GameEntity(
            id = gameId,
            initialGameState = initialGameState,
            currentGameState = initialSteps.lastOrNull()?.gameState ?: initialGameState,
            nextActionIndex = initialSteps.maxOfOrNull { it.action.actionIndex + 1 } ?: 0,
        )
        gameStore.createGame(
            game = game,
            steps = initialSteps.map { step -> step.toEntity(gameId) },
        )
        return game
    }

    fun submitAction(
        gameId: String,
        action: GameAction,
        continueAiTurns: Boolean = true,
    ): SubmitActionResult {
        println("starting action ${action.actionIndex}")
        val game = gameStore.getGame(gameId)
        val existingSteps = gameStore.getSteps(gameId).map(GameStepEntity::step)
        val submitResult = GameMgr.submitAction(
            existingSteps = existingSteps,
            mapConfig = DefaultMapConfig.value,
            gameId = gameId,
            action = action,
            continueAiTurns = continueAiTurns,
        )
        val actionStep = submitResult.actionStep
        val aiSteps = submitResult.aiSteps
        val newSteps = listOf(actionStep) + aiSteps
        gameStore.appendSteps(
            gameId = gameId,
            steps = newSteps.map { step -> step.toEntity(gameId) },
        )
        val updatedGame = game.copy(
            currentGameState = newSteps.lastOrNull()?.gameState ?: game.gameState,
            nextActionIndex = newSteps.maxOfOrNull { it.action.actionIndex + 1 } ?: game.nextActionIndex,
        )
        gameStore.updateGame(updatedGame)

        println("finished action ${action.actionIndex}")
        return SubmitActionResult(
            actionStep = actionStep,
            aiSteps = aiSteps,
        )
    }

    private fun joinGame(request: GameServiceRequest.JoinGame): JoinedGameState {
        val gameSteps = gameStore.getSteps(request.gameId).map(GameStepEntity::step)
        return JoinedGameState(
            gameId = request.gameId,
            mapConfig = DefaultMapConfig.value,
            initialSteps = gameSteps.toViewSteps(request.playerId),
        )
    }

    private fun leaveGame(request: GameServiceRequest.LeaveGame): String = "left:${request.gameId}"

    private fun submitAction(request: GameServiceRequest.SubmitAction): SubmitActionResult =
        submitAction(
            gameId = request.gameId,
            action = request.action,
            continueAiTurns = true,
        )

    private fun randomUuidString(): String {
        val bytes = Random.nextBytes(16)
        bytes[6] = ((bytes[6].toInt() and 0x0f) or 0x40).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3f) or 0x80).toByte()
        return buildString(36) {
            bytes.forEachIndexed { index, byte ->
                if (index == 4 || index == 6 || index == 8 || index == 10) {
                    append('-')
                }
                val value = byte.toInt() and 0xff
                append((value / 16).toString(16))
                append((value % 16).toString(16))
            }
        }
    }

    private fun currentTimeMillis(): Long =
        kotlin.time.Clock.System.now().toEpochMilliseconds()
}

package com.lithylabs.allies.shared.service

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

/**
 * Application service for game operations.
 *
 * This class owns the typed game API boundary, dispatching [GameServiceRequest] values to the
 * managers and domain logic that implement login, matchmaking, joining, action submission, and
 * event polling. It deliberately does not own transport concerns such as JSON parsing, HTTP status
 * codes, CORS headers, request ids, or request logging; those belong to the endpoint/adapters that
 * call [handle].
 */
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

    /**
     * Converts the transport-facing [GameServiceRequest] sealed types into plain service parameters.
     *
     * Request objects should stay at this boundary. The methods called from here should take the
     * specific values they need, which keeps game/service logic independent from request wrappers and
     * makes each operation's inputs explicit at the call site.
     */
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
                state = joinGame(
                    gameId = request.gameId,
                    playerId = request.playerId,
                ),
            )
            is GameServiceRequest.LeaveGame -> GameServiceResponse.LeaveGame(
                status = leaveGame(
                    gameId = request.gameId,
                ),
            )
            is GameServiceRequest.SubmitAction -> GameServiceResponse.SubmitAction(
                result = submitAction(
                    gameId = request.gameId,
                    viewerPlayerId = request.viewerPlayerId,
                    action = request.action,
                ),
            )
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

    private fun submitAction(
        gameId: String,
        viewerPlayerId: String,
        action: GameAction,
        continueAiTurns: Boolean = true,
    ): SubmitActionResponse {
        println("starting action ${action.actionIndex}")
        val game = gameStore.getGame(gameId)
        val existingSteps = gameStore.getSteps(gameId).map(GameStepEntity::step)
        try {
            val actionStep = GameMgr.submitPlayerAction(
                existingSteps = existingSteps,
                mapConfig = DefaultMapConfig.value,
                gameId = gameId,
                action = action,
            )
            val acceptedActionGame = appendStepsAndUpdateGame(
                game = game,
                steps = listOf(actionStep),
            )
            if (continueAiTurns) {
                try {
                    val aiSteps = GameMgr.continueAiActionsAfterSubmittedAction(
                        existingSteps = existingSteps,
                        mapConfig = DefaultMapConfig.value,
                        gameId = gameId,
                        action = action,
                        actionStep = actionStep,
                    )
                    if (aiSteps.isNotEmpty()) {
                        appendStepsAndUpdateGame(
                            game = acceptedActionGame,
                            steps = aiSteps,
                        )
                    }
                } catch (error: Exception) {
                    error.printStackTrace()
                }
            }

            println("finished action ${action.actionIndex}")
            return SubmitActionResponse(
                playerStep = actionStep.toViewStep(viewerPlayerId),
            )
        } catch (e: ErrorCodeException) {
            println("failed action ${existingSteps.lastOrNull()?.action?.actionIndex ?: -1}")
            e.printStackTrace()
            return SubmitActionResponse(
                playerStep = lastGoodStep(
                    gameId = gameId,
                    viewerPlayerId = viewerPlayerId,
                ),
                rejected = true,
                errorCode = e.errorCode.code,
                errorMessage = e.message,
                errorParams = e.params,
            )
        } catch (e: Exception) {
            println("failed action ${existingSteps.lastOrNull()?.action?.actionIndex ?: -1}")
            e.printStackTrace()
            return SubmitActionResponse(
                playerStep = lastGoodStep(
                    gameId = gameId,
                    viewerPlayerId = viewerPlayerId,
                ),
                rejected = true,
                errorMessage = e.message,
            )
        }
    }

    private fun appendStepsAndUpdateGame(
        game: GameEntity,
        steps: List<GameStep>,
    ): GameEntity {
        gameStore.appendSteps(
            gameId = game.id,
            steps = steps.map { step -> step.toEntity(game.id) },
        )
        val updatedGame = game.copy(
            currentGameState = steps.lastOrNull()?.gameState ?: game.gameState,
            nextActionIndex = steps.maxOfOrNull { it.action.actionIndex + 1 } ?: game.nextActionIndex,
        )
        gameStore.updateGame(updatedGame)
        return updatedGame
    }

    private fun joinGame(
        gameId: String,
        playerId: String,
    ): JoinedGameState {
        val gameSteps = gameStore.getSteps(gameId).map(GameStepEntity::step)
        return JoinedGameState(
            gameId = gameId,
            mapConfig = DefaultMapConfig.value,
            initialSteps = gameSteps.toViewSteps(playerId),
        )
    }

    private fun leaveGame(gameId: String): String = "left:$gameId"

    private fun lastGoodStep(
        gameId: String,
        viewerPlayerId: String,
    ): GameViewStep {
        val step = gameStore.getSteps(gameId)
            .map(GameStepEntity::step)
            .lastOrNull()
            ?: ErrorCode.GAME_NOT_FOUND.raise("gameId" to gameId)
        return step.toViewStep(viewerPlayerId)
    }

    private fun GameStep.toViewStep(viewerPlayerId: String): GameViewStep =
        GameViewStep(
            action = action,
            view = GameMgr.convertToView(gameState, viewerPlayerId),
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

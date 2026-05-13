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
            is GameServiceRequest.GetGameUpdates -> GameServiceResponse.GetGameUpdates(
                update = gameUpdate(
                    gameId = request.gameId,
                    playerId = request.playerId,
                    afterActionIndex = request.afterActionIndex,
                ),
            )
        }

    fun createGame(
        gameId: String,
        players: List<PlayerState>,
        mapConfig: MapConfig,
        initialTroopsPerPlayer: Int = 0,
    ): GameEntity {
        val random = Random(gameId.hashCode())
        val initialAction = GameLogic.createInitialAction(
            mapConfig = mapConfig,
            players = players,
            initialTroopsPerPlayer = initialTroopsPerPlayer,
            random = random,
        )
        val initialStep = initialAction.toGameStep()
        val game = GameEntity(
            id = gameId,
            lastActionIndex = initialStep.action.actionIndex,
        )
        gameStore.createGame(
            game = game,
            steps = listOf(initialStep.toEntity(gameId)),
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
        val latestStep = latestStep(gameId)
        try {
            val submitResult = GameRunner.submitAction(
                currentGameState = latestStep.gameState,
                previousAction = latestStep.action,
                mapConfig = DefaultMapConfig.value,
                gameId = gameId,
                action = action,
                continueAiTurns = continueAiTurns,
            )
            val actionStep = submitResult.playerAction.toGameStep()
            val acceptedActionGame = appendStepsAndUpdateGame(
                game = game,
                steps = listOf(actionStep),
            )
            val aiSteps = submitResult.aiActions.map { applied -> applied.toGameStep() }
            if (aiSteps.isNotEmpty()) {
                appendStepsAndUpdateGame(
                    game = acceptedActionGame,
                    steps = aiSteps,
                )
            }

            println("finished action ${action.actionIndex}")
            return SubmitActionResponse(
                update = actionStep.toPlayerGameUpdate(viewerPlayerId),
            )
        } catch (e: ErrorCodeException) {
            println("failed action ${latestStep.action.actionIndex}")
            e.printStackTrace()
            return SubmitActionResponse(
                update = lastGoodUpdate(
                    gameId = gameId,
                    viewerPlayerId = viewerPlayerId,
                ),
                rejected = true,
                errorCode = e.errorCode.code,
                errorMessage = e.message,
                errorParams = e.params,
            )
        } catch (e: Exception) {
            println("failed action ${latestStep.action.actionIndex}")
            e.printStackTrace()
            return SubmitActionResponse(
                update = lastGoodUpdate(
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
            lastActionIndex = steps.maxOfOrNull { it.action.actionIndex } ?: game.lastActionIndex,
        )
        val lastStepActionIndex = steps.lastOrNull()?.action?.actionIndex ?: game.lastActionIndex
        check(updatedGame.lastActionIndex == lastStepActionIndex) {
            "Updated game lastActionIndex ${updatedGame.lastActionIndex} does not match last step actionIndex $lastStepActionIndex"
        }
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
            initialUpdate = PlayerGameUpdate(
                playerId = playerId,
                latestGameView = GameProjector.projectView(gameSteps.last().gameState, playerId),
                actions = gameSteps.map { step -> step.action },
            ),
        )
    }

    private fun leaveGame(gameId: String): String = "left:$gameId"

    private fun lastGoodUpdate(
        gameId: String,
        viewerPlayerId: String,
    ): PlayerGameUpdate {
        val step = latestStep(gameId)
        return step.toPlayerGameUpdate(viewerPlayerId)
    }

    private fun gameUpdate(
        gameId: String,
        playerId: String,
        afterActionIndex: Int,
    ): PlayerGameUpdate {
        val latestStep = latestStep(gameId)
        val actions = gameStore.getStepsAfter(
            gameId = gameId,
            afterActionIndex = afterActionIndex,
        ).map { stepEntity -> stepEntity.step.action }
        return PlayerGameUpdate(
            playerId = playerId,
            latestGameView = GameProjector.projectView(latestStep.gameState, playerId),
            actions = actions,
        )
    }

    private fun latestStep(gameId: String): GameStep =
        gameStore.getLatestStep(gameId)?.step
            ?: ErrorCode.GAME_NOT_FOUND.raise("gameId" to gameId)

    private fun GameStep.toPlayerGameUpdate(playerId: String): PlayerGameUpdate =
        PlayerGameUpdate(
            playerId = playerId,
            latestGameView = GameProjector.projectView(gameState, playerId),
            actions = listOf(action),
        )

    private fun AppliedGameAction.toGameStep(): GameStep =
        GameStep(
            action = action,
            gameState = gameState,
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

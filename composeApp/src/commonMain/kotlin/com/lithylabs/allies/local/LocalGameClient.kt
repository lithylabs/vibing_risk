package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.local.eventbus.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*

class LocalGameClient(
    override val playerId: String = "",
    override val eventBus: GameEventBus = GameEventBus(),
) : GameClient {
    private var activeGame: LocalGameHandle? = null
    private var joinedGame: JoinedGameConnection? = null
    private val viewListsByPlayerId = mutableMapOf<String, GameViewList>()

    fun createGame(
        playerId: String,
        numberAis: Int,
        mapConfig: MapConfig = DefaultMapConfig.value,
    ): String {
        val gameId = generateGameId()
        val random = Random(gameId.hashCode())
        val players = GamePlayerFactory.createPlayers(
            humanIds = listOf(playerId),
            aiControllers = GamePlayerFactory.randomAiControllers(numberAis, random),
            random = random,
        )
        val initialAction = GameLogic.createInitialAction(
            mapConfig = mapConfig,
            players = players,
            random = random,
        )
        activeGame = LocalGameHandle(
            gameId = gameId,
            mapConfig = mapConfig,
            steps = mutableListOf(initialAction.toGameStep()),
        )
        joinedGame = null
        viewListsByPlayerId.clear()
        return gameId
    }

    override suspend fun joinGame(
        gameId: String,
        playerId: String,
    ) {
        val game = requireGame(gameId)
        joinedGame = joinedGame
            ?.takeIf { it.gameId == gameId }
            ?.let { existingConnection ->
                existingConnection.copy(playerIds = (existingConnection.playerIds + playerId).distinct())
            }
            ?: JoinedGameConnection(
                gameId = gameId,
                playerIds = listOf(playerId),
            )
        viewListsByPlayerId.getOrPut(playerId) {
            GameViewList(game.steps.toPlayerGameUpdate(playerId))
        }
    }

    override fun gameViewList(playerId: String): GameViewList =
        viewListsByPlayerId[playerId] ?: error("Player $playerId has not joined a local game")

    override fun mapConfig(playerId: String): MapConfig {
        gameViewList(playerId)
        return activeGame?.mapConfig ?: error("Player $playerId has not joined a local game")
    }

    override fun actions(playerId: String): List<GameAction> =
        gameViewList(playerId).actions

    override fun authoritativeGameView(playerId: String): GameView =
        gameViewList(playerId).authoritativeGameView

    override fun getGameView(playerId: String, actionIndex: Int): GameView? =
        gameViewList(playerId).getGameView(actionIndex)

    override fun latestActionIndex(playerId: String): Int =
        gameViewList(playerId).latestActionIndex

    override fun viewChangedVersion(playerId: String): Int =
        gameViewList(playerId).viewsChangedVersion

    override suspend fun leaveGame(gameId: String, playerIds: List<String>) {
        if (joinedGame?.gameId == gameId) {
            joinedGame = null
        }
    }

    override suspend fun submitAction(gameId: String, action: GameAction): GameAction? {
        val game = requireGame(gameId)
        val submitResult = runCatching {
            val latestStep = game.steps.last()
            GameRunner.submitAction(
                currentGameState = latestStep.gameState,
                previousAction = latestStep.action,
                mapConfig = game.mapConfig,
                gameId = gameId,
                action = action,
                continueAiTurns = true,
            )
        }.getOrElse { error ->
            recoverFromSubmitError(
                game = game,
                error = error,
            )
            return null
        }
        val actionStep = submitResult.playerAction.toGameStep()
        val aiSteps = submitResult.aiActions.map { applied -> applied.toGameStep() }
        val newSteps = listOf(actionStep) + aiSteps
        if (newSteps.isNotEmpty()) {
            game.steps += newSteps
            val joinedConnection = joinedGame
            if (joinedConnection?.gameId == gameId) {
                publishSteps(
                    playerIds = joinedConnection.playerIds,
                    steps = listOf(actionStep),
                )
                publishSteps(
                    playerIds = joinedConnection.playerIds,
                    steps = aiSteps,
                )
            }
            notifyTurnChanges(newSteps.map(GameStep::action))
        }
        return null
    }

    private data class LocalGameHandle(
        val gameId: String,
        val mapConfig: MapConfig,
        val steps: MutableList<GameStep>,
    )

    private data class JoinedGameConnection(
        val gameId: String,
        val playerIds: List<String>,
    )

    private fun requireGame(gameId: String): LocalGameHandle =
        activeGame?.takeIf { it.gameId == gameId }
            ?: error("Local game $gameId was not found")

    private fun recoverFromSubmitError(
        game: LocalGameHandle,
        error: Throwable,
    ) {
        val joinedConnection = joinedGame?.takeIf { it.gameId == game.gameId } ?: return
        val errorCode = (error as? ErrorCodeException)?.errorCode?.code
        val message = error.message ?: "Action failed. Your game state was refreshed."
        GameProjector.projectPlayerUpdates(
            steps = game.steps,
            playerIds = joinedConnection.playerIds,
        ).forEach { update ->
            val viewList = viewListsByPlayerId.getValue(update.playerId)
            viewList.reset(update)
            eventBus.publish(
                PlayerUpdateEvent(
                    playerId = update.playerId,
                    latestActionIndex = viewList.latestActionIndex,
                    viewsChangedVersion = viewList.viewsChangedVersion,
                    isReset = true,
                    message = message,
                    errorCode = errorCode,
                )
            )
        }
    }

    private fun publishSteps(
        playerIds: List<String>,
        steps: List<GameStep>,
    ) {
        if (steps.isEmpty()) {
            return
        }
        GameProjector.projectPlayerUpdates(
            steps = steps,
            playerIds = playerIds,
        ).forEach { update ->
            val viewList = viewListsByPlayerId.getValue(update.playerId)
            val changed = viewList.reconcileAuthoritative(update)
            if (changed) {
                eventBus.publish(
                    PlayerUpdateEvent(
                        playerId = update.playerId,
                        latestActionIndex = viewList.latestActionIndex,
                        viewsChangedVersion = viewList.viewsChangedVersion,
                    )
                )
            }
        }
    }

    private fun List<GameStep>.toPlayerGameUpdate(playerId: String): PlayerGameUpdate =
        PlayerGameUpdate(
            playerId = playerId,
            latestGameView = GameProjector.projectView(last().gameState, playerId),
            actions = map(GameStep::action),
        )

    private fun AppliedGameAction.toGameStep(): GameStep =
        GameStep(
            action = action,
            gameState = gameState,
        )

    private fun notifyTurnChanges(actions: List<GameAction>) {
        actions
            .filterIsInstance<GameAction.EndTurn>()
            .forEach { action ->
                eventBus.publish(TurnChangedEvent(action.nextPlayerId))
            }
    }

    private fun generateGameId(): String {
        var gameId: String
        do {
            gameId = Random.nextInt(1_000, 10_000).toString()
        } while (activeGame?.gameId == gameId)
        return gameId
    }

}

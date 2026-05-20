package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.local.eventbus.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*

/**
 * In-process [GameClient] used for local games.
 *
 * Local games use the same [GamePlayService] submit pipeline as remote games, backed by an
 * in-memory store. This client owns local view lists and event publication for the UI, but it does
 * not own gameplay rules or AI continuation.
 */
class LocalGameClient(
    override val playerId: String = "",
    override val eventBus: GameEventBus = GameEventBus(),
    private val debugGameId: String? = "6511",
) : GameClient {
    private val gameStore = InMemoryGameStore()
    private val mapConfigsByGameId = mutableMapOf<String, MapConfig>()
    private val gamePlayService = GamePlayService(
        gameStore = gameStore,
        mapConfigForGame = { gameId ->
            mapConfigsByGameId[gameId] ?: error("Local game $gameId was not found")
        },
    )
    private var activeGameId: String? = null
    private var joinedGame: JoinedGameConnection? = null
    private val viewListsByPlayerId = mutableMapOf<String, GameViewList>()

    fun createGame(
        playerId: String,
        numberAis: Int,
        mapConfig: MapConfig = DefaultMapConfig.value,
    ): String {
        val gameId = debugGameId?.takeIf(String::isNotBlank) ?: generateGameId()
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
        gameStore.createGame(
            game = GameEntity(
                id = gameId,
                lastActionIndex = initialAction.action.actionIndex,
                initialGameState = initialAction.gameState,
                currentGameState = initialAction.gameState,
            ),
            actions = listOf(initialAction.action.toEntity(gameId)),
        )
        mapConfigsByGameId[gameId] = mapConfig
        activeGameId = gameId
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
            GameViewList(
                PlayerGameUpdate(
                    playerId = playerId,
                    latestGameView = GameProjector.projectView(game.currentGameState, playerId),
                    actions = gameStore.getActions(gameId).map(GameActionEntity::action),
                )
            )
        }
    }

    override fun gameViewList(playerId: String): GameViewList =
        viewListsByPlayerId[playerId] ?: error("Player $playerId has not joined a local game")

    override fun mapConfig(playerId: String): MapConfig {
        gameViewList(playerId)
        val gameId = activeGameId ?: error("Player $playerId has not joined a local game")
        return mapConfigsByGameId[gameId] ?: error("Player $playerId has not joined a local game")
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
        requireGame(gameId)
        val result = runCatching {
            gamePlayService.submitAction(
                gameId = gameId,
                action = action,
                continueAiTurns = true,
            )
        }.getOrElse { error ->
            recoverFromSubmitError(
                gameId = gameId,
                error = error,
            )
            return null
        }
        val actionStep = result.submittedAction.toGameStep()
        val aiSteps = result.aiActions.map { applied -> applied.toGameStep() }
        val newSteps = listOf(actionStep) + aiSteps
        if (newSteps.isNotEmpty()) {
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

    private data class JoinedGameConnection(
        val gameId: String,
        val playerIds: List<String>,
    )

    private fun requireGame(gameId: String): GameEntity {
        if (activeGameId != gameId || gameId !in mapConfigsByGameId) {
            error("Local game $gameId was not found")
        }
        return gameStore.getGame(gameId)
    }

    private fun recoverFromSubmitError(
        gameId: String,
        error: Throwable,
    ) {
        val joinedConnection = joinedGame?.takeIf { it.gameId == gameId } ?: return
        val errorCode = (error as? ErrorCodeException)?.errorCode?.code
        val message = error.message ?: "Action failed. Your game state was refreshed."
        joinedConnection.playerIds.forEach { playerId ->
            val update = localPlayerGameUpdate(
                gameId = gameId,
                playerId = playerId,
            )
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

    private fun localPlayerGameUpdate(
        gameId: String,
        playerId: String,
    ): PlayerGameUpdate {
        val game = gameStore.getGame(gameId)
        return PlayerGameUpdate(
            playerId = playerId,
            latestGameView = GameProjector.projectView(game.currentGameState, playerId),
            actions = gameStore.getActions(gameId).map(GameActionEntity::action),
        )
    }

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
        } while (activeGameId == gameId)
        return gameId
    }

}

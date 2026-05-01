package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*

class LocalClientGameService(
    override val playerId: Int = -1,
) : ClientGameService {
    private var activeGame: LocalGameHandle? = null
    private var joinedGame: JoinedGameConnection? = null
    private val playerTurnListeners = linkedSetOf<PlayerTurnListener>()

    override fun addPlayerTurnListener(listener: PlayerTurnListener): EventSubscription {
        playerTurnListeners += listener
        return EventSubscription { playerTurnListeners -= listener }
    }

    fun createGame(
        playerId: Int,
        numberAis: Int,
        mapConfig: MapConfig = DefaultMapConfig.value,
    ): String {
        val gameId = generateGameId()
        val random = Random(gameId.hashCode())
        val players = GamePlayerFactory.createPlayers(
            humanIds = listOf(playerId),
            aiControllers = List(numberAis) { PlayerController.RandomAi },
            random = random,
        )
        val initialGameState = GameLogic.initializeBoard(
            mapConfig = mapConfig,
            players = players,
            random = random,
        )
        activeGame = LocalGameHandle(
            gameId = gameId,
            mapConfig = mapConfig,
            steps = GameMgr.createGame(initialGameState).toMutableList(),
        )
        joinedGame = null
        return gameId
    }

    override suspend fun joinGame(
        gameId: String,
        playerId: Int,
        updateListener: PlayerUpdateListener,
    ): JoinedGameState {
        val game = requireGame(gameId)
        joinedGame = joinedGame
            ?.takeIf { it.gameId == gameId && it.updateListener === updateListener }
            ?.let { existingConnection ->
                existingConnection.copy(playerIds = (existingConnection.playerIds + playerId).distinct())
            }
            ?: JoinedGameConnection(
                gameId = gameId,
                playerIds = listOf(playerId),
                updateListener = updateListener,
            )
        return JoinedGameState(
            gameId = gameId,
            mapConfig = game.mapConfig,
            initialSteps = GameMgr.toViewSteps(game.steps, playerId),
        )
    }

    override suspend fun leaveGame(gameId: String, playerIds: List<Int>) {
        if (joinedGame?.gameId == gameId) {
            joinedGame = null
        }
    }

    override suspend fun submitAction(gameId: String, action: GameAction): GameAction? {
        val game = requireGame(gameId)
        val submitResult = GameMgr.submitAction(
            existingSteps = game.steps,
            mapConfig = game.mapConfig,
            gameId = gameId,
            action = action,
            continueAiTurns = true,
        )
        val actionStep = submitResult.actionStep
        val aiSteps = submitResult.aiSteps
        val newSteps = listOf(actionStep) + aiSteps
        if (newSteps.isNotEmpty()) {
            game.steps += newSteps
            val joinedConnection = joinedGame
            if (joinedConnection?.gameId == gameId) {
                publishSteps(
                    updateListener = joinedConnection.updateListener,
                    playerIds = joinedConnection.playerIds,
                    steps = listOf(actionStep),
                )
                publishSteps(
                    updateListener = joinedConnection.updateListener,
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
        val playerIds: List<Int>,
        val updateListener: PlayerUpdateListener,
    )

    private fun requireGame(gameId: String): LocalGameHandle =
        activeGame?.takeIf { it.gameId == gameId }
            ?: error("Local game $gameId was not found")

    private fun publishSteps(
        updateListener: PlayerUpdateListener,
        playerIds: List<Int>,
        steps: List<GameStep>,
    ) {
        if (steps.isEmpty()) {
            return
        }
        GameMgr.toPlayerUpdates(
            steps = steps,
            playerIds = playerIds,
        ).forEach { update ->
            updateListener.onUpdate(update.playerId, update.steps)
        }
    }

    private fun notifyTurnChanges(actions: List<GameAction>) {
        actions
            .filterIsInstance<GameAction.EndTurn>()
            .forEach { action ->
                playerTurnListeners.forEach { listener ->
                    listener.onTurnChanged(action.nextPlayerId)
                }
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

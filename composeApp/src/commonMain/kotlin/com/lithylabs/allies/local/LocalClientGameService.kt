package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import com.lithylabs.allies.ui.*
import kotlinx.coroutines.*
import kotlin.random.*

class LocalClientGameService(
    override val playerId: Int = -1,
    initialMapConfig: MapConfig? = null,
) : ClientGameService {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var mapConfig: MapConfig? = initialMapConfig
    private var activeGame: LocalGameHandle? = null
    private var joinedGame: JoinedGameConnection? = null
    private var nextGameId = 1

    init {
        if (initialMapConfig == null) {
            serviceScope.launch {
                mapConfig = loadMapConfig()
            }
        }
    }

    override fun createGame(playerId: Int, numberAis: Int): String {
        val playerIds = listOf(playerId) + generateAiPlayerIds(
            localPlayerId = playerId,
            aiCount = numberAis,
        )
        val playerControllers = playerIds.associateWith { resolvedPlayerId ->
            if (resolvedPlayerId == playerId) PlayerController.Human else PlayerController.RandomAi
        }
        val gameId = "local-${nextGameId++}"
        val initialGameState = GameLogic.initializeBoard(
            mapConfig = requireMapConfig(),
            playerIds = playerIds,
            playerControllers = playerControllers,
            random = Random(gameId.hashCode()),
        )
        activeGame = LocalGameHandle(
            gameId = gameId,
            initialGameState = initialGameState,
            steps = GameMgr.createGame(initialGameState).toMutableList(),
        )
        joinedGame = null
        return gameId
    }

    override fun joinGame(
        gameId: String,
        playerIds: List<Int>,
        updateListener: UpdateListener,
    ): JoinedGameState {
        val game = requireGame(gameId)
        joinedGame = JoinedGameConnection(
            gameId = gameId,
            playerIds = playerIds,
            updateListener = updateListener,
        )
        return JoinedGameState(
            gameId = gameId,
            mapConfig = requireMapConfig(),
            playerSteps = playerIds.associateWith { resolvedPlayerId ->
                GameMgr.toViewSteps(game.steps, resolvedPlayerId)
            },
            activePlayerId = game.steps.last().gameState.currentPlayerId,
        )
    }

    override fun leaveGame(gameId: String, playerIds: List<Int>) {
        if (joinedGame?.gameId == gameId) {
            joinedGame = null
        }
    }

    override fun submitAction(gameId: String, action: GameAction): ClientSubmitActionResult {
        val game = requireGame(gameId)
        val submitResult = GameMgr.submitAction(
            existingSteps = game.steps,
            mapConfig = requireMapConfig(),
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
        }
        return ClientSubmitActionResult.Accepted(resolvedAction = null)
    }

    private data class LocalGameHandle(
        val gameId: String,
        val initialGameState: GameState,
        val steps: MutableList<GameStep>,
    )

    private data class JoinedGameConnection(
        val gameId: String,
        val playerIds: List<Int>,
        val updateListener: UpdateListener,
    )

    private fun requireGame(gameId: String): LocalGameHandle =
        activeGame?.takeIf { it.gameId == gameId }
            ?: error("Local game $gameId was not found")

    private fun requireMapConfig(): MapConfig =
        mapConfig ?: error("LocalClientGameService mapConfig has not been configured")

    private fun publishSteps(
        updateListener: UpdateListener,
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
            updateListener.receive(GameUpdateMessage(update))
        }
    }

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

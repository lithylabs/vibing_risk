package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import com.lithylabs.allies.ui.*
import kotlinx.coroutines.*

class LocalClientGameService(
    override val playerId: Int = -1,
    initialMapConfig: MapConfig? = null,
) : ClientGameService {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var mapConfig: MapConfig? = initialMapConfig
    private val gameStore = InMemoryGameStore()
    private val updateSubscriptionHub = LocalUpdateSubscriptionHub()
    private val gameService by lazy {
        GameService(
            gameStore = gameStore,
            updateSubscriptionHub = updateSubscriptionHub,
            mapConfig = requireMapConfig(),
        )
    }
    private val joinedGames = mutableMapOf<String, JoinedConnection>()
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
        gameService.createGame(
            gameId = gameId,
            playerIds = playerIds,
            playerControllers = playerControllers,
        )
        return gameId
    }

    override fun joinGame(
        gameId: String,
        playerIds: List<Int>,
        updateListener: UpdateListener,
    ): JoinedGameState {
        val connectionId = "local-$gameId-${playerIds.sorted().joinToString("-")}"
        updateSubscriptionHub.registerConnection(connectionId, updateListener)
        playerIds.forEach { resolvedPlayerId ->
            updateSubscriptionHub.subscribeToGame(connectionId, gameId, resolvedPlayerId)
        }
        joinedGames[gameId] = JoinedConnection(
            connectionId = connectionId,
            updateListener = updateListener,
        )
        val game = gameStore.getGame(gameId)
        return JoinedGameState(
            gameId = gameId,
            mapConfig = requireMapConfig(),
            playerSteps = playerIds.associateWith { resolvedPlayerId ->
                game.toSteps(resolvedPlayerId)
            },
            activePlayerId = game.gameState.currentPlayerId,
        )
    }

    override fun leaveGame(gameId: String, playerIds: List<Int>) {
        val joinedConnection = joinedGames.remove(gameId)
        if (joinedConnection != null) {
            updateSubscriptionHub.unsubscribeFromGame(joinedConnection.connectionId, gameId)
            updateSubscriptionHub.unregisterConnection(joinedConnection.connectionId, joinedConnection.updateListener)
        }
    }

    override fun submitAction(gameId: String, action: GameAction): ClientSubmitActionResult {
        gameService.submitAction(gameId, action)
        return ClientSubmitActionResult.Accepted(resolvedAction = null)
    }

    private data class JoinedConnection(
        val connectionId: String,
        val updateListener: UpdateListener,
    )

    private fun requireMapConfig(): MapConfig =
        mapConfig ?: error("LocalClientGameService mapConfig has not been configured")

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

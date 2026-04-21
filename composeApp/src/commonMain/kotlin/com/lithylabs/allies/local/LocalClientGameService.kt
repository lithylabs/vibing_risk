package com.lithylabs.allies.local

import com.lithylabs.allies.*
import com.lithylabs.allies.remote.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*

class LocalClientGameService : ClientGameService {
    override val playerId: Int = -1

    private var mapConfig: MapConfig? = null
    private val updateSubscriptionHub = LocalUpdateSubscriptionHub()
    private val gameApi by lazy {
        SimulatedGameApi(
            lambda = SimulatedGameServiceLambda(
                mapConfig = requireMapConfig(),
                updateSubscriptionHub = updateSubscriptionHub,
            )
        )
    }
    private val joinedGames = mutableMapOf<String, JoinedConnection>()

    fun configureMap(mapConfig: MapConfig) {
        this.mapConfig = mapConfig
    }

    override fun createGame(playerId: Int, numberAis: Int): String =
        gameApi.createGame(
            GameServiceRequest.CreateGame(
                playerId = playerId,
                aiCount = numberAis,
            )
        ).gameId

    override fun joinGame(
        gameId: String,
        playerIds: List<Int>,
        updateListener: UpdateListener,
    ): JoinedGameState {
        val connectionId = "local-$gameId-${playerIds.sorted().joinToString("-")}"
        updateSubscriptionHub.registerConnection(connectionId, updateListener)
        playerIds.forEach { playerId ->
            updateSubscriptionHub.subscribeToGame(connectionId, gameId, playerId)
        }
        joinedGames[gameId] = JoinedConnection(
            connectionId = connectionId,
            updateListener = updateListener,
        )
        return gameApi.joinGame(
            GameServiceRequest.JoinGame(
                gameId = gameId,
                playerIds = playerIds,
            )
        ).state
    }

    override fun leaveGame(gameId: String, playerIds: List<Int>) {
        gameApi.leaveGame(
            GameServiceRequest.LeaveGame(
                gameId = gameId,
                playerIds = playerIds,
            )
        )
        val joinedConnection = joinedGames.remove(gameId) ?: return
        updateSubscriptionHub.unsubscribeFromGame(joinedConnection.connectionId, gameId)
        updateSubscriptionHub.unregisterConnection(joinedConnection.connectionId, joinedConnection.updateListener)
    }

    override fun submitAction(gameId: String, action: GameAction): Boolean =
        gameApi.submitAction(
            GameServiceRequest.SubmitAction(
                gameId = gameId,
                action = action,
            )
        ).accepted

    private data class JoinedConnection(
        val connectionId: String,
        val updateListener: UpdateListener,
    )

    private fun requireMapConfig(): MapConfig =
        mapConfig ?: error("LocalClientGameService mapConfig has not been configured")
}

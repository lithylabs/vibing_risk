package com.lithylabs.allies.shared.game.host

import com.lithylabs.allies.shared.feature.game.api.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.game.host.store.*
import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.view.*
import com.lithylabs.allies.shared.game.service.*
import kotlin.random.*


class GameCommandService(
    private val gameStore: GameStore,
    private val updateSubscriptionHub: UpdateSubscriptionHub,
    private val mapConfig: MapConfig,
) {
    @Suppress("unused")
    fun createGame(request: CreateGameRequest): CreateGameResult {
        val localPlayerId = 0
        val playerIds = (0..request.aiCount).toList()
        val playerControllers = playerIds.associateWith { playerId ->
            if (playerId == localPlayerId) {
                PlayerController.Human
            } else {
                PlayerController.RandomAi
            }
        }
        val game = createGame(
            gameId = generateGameId(),
            playerIds = playerIds,
            playerControllers = playerControllers,
            initialTroopsPerPlayer = request.initialTroopsPerPlayer,
        )
        return CreateGameResult(
            gameId = game.id,
            localPlayerId = localPlayerId,
            game = game,
        )
    }

    fun createGame(
        gameId: String,
        playerIds: List<Int>,
        playerControllers: Map<Int, PlayerController>,
        initialTroopsPerPlayer: Int = 0,
    ): StoredGame {
        val game = GameHost.createGame(
            gameId = gameId,
            playerIds = playerIds,
            playerControllers = playerControllers,
            mapConfig = mapConfig,
            initialTroopsPerPlayer = initialTroopsPerPlayer,
        )
        gameStore.storeGame(game)
        return game
    }

    fun submitAction(
        gameId: String,
        action: GameAction,
    ): GameActionResult {
        val game = gameStore.getGame(gameId)
        val hosted = GameHost.submitAction(
            game = game,
            mapConfig = mapConfig,
            action = action,
        )
        if (hosted.result is GameActionResult.Rejected) {
            return hosted.result
        }

        gameStore.storeGame(hosted.game)
        val subscribedPlayerIds = updateSubscriptionHub.subscribedPlayerIds(gameId)
        if (subscribedPlayerIds.isEmpty()) {
            return hosted.result
        }
        updateSubscriptionHub.sendToGameSubscribers(
            gameId = gameId,
            updates = hosted.game.toPlayerUpdates(
                playerIds = subscribedPlayerIds.toList(),
                fromActionIndex = game.actions.size,
            ),
        )

        return hosted.result
    }

    private fun generateGameId(): String =
        Random.nextLong().toString(radix = 16)
}

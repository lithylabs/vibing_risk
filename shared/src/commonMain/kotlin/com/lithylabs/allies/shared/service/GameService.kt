package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*


class GameService(
    private val gameStore: GameStore,
    private val updateSubscriptionHub: UpdateSubscriptionHub,
    private val mapConfig: MapConfig,
) {
    fun createGame(
        gameId: String,
        playerIds: List<Int>,
        playerControllers: Map<Int, PlayerController>,
        initialTroopsPerPlayer: Int = 0,
    ): GameEntity {
        val resolvedInitialTroopsPerPlayer = initialTroopsPerPlayer.takeIf { it > 0 }
            ?: GameLogic.initialTroopsPerPlayer(playerIds.size)
        val initialGameState = GameLogic.initializeBoard(
            mapConfig = mapConfig,
            playerIds = playerIds,
            playerControllers = playerControllers,
            initialTroopsPerPlayer = resolvedInitialTroopsPerPlayer,
        )
        val game = GameEntity(
            id = gameId,
            initialGameState = initialGameState,
            steps = GameMgr.createGame(initialGameState),
        )
        gameStore.storeGame(game)
        return game
    }

    fun submitAction(
        gameId: String,
        action: GameAction,
    ): GameActionResult {
        val game = gameStore.getGame(gameId)
        val newSteps = GameMgr.submitAction(
            existingSteps = game.steps,
            mapConfig = mapConfig,
            action = action,
        )
        val updatedGame = game.copy(
            steps = game.steps + newSteps,
        )
        gameStore.storeGame(updatedGame)
        val subscribedPlayerIds = updateSubscriptionHub.subscribedPlayerIds(gameId)
        if (subscribedPlayerIds.isEmpty()) {
            return GameActionResult.Accepted(
                resolvedAction = newSteps.firstOrNull()?.action,
            )
        }
        updateSubscriptionHub.sendToGameSubscribers(
            gameId = gameId,
            updates = GameMgr.toPlayerUpdates(
                steps = newSteps,
                playerIds = subscribedPlayerIds.toList(),
            ),
        )

        return GameActionResult.Accepted(
            resolvedAction = newSteps.firstOrNull()?.action,
        )
    }

    private fun generateGameId(): String =
        Random.nextLong().toString(radix = 16)
}

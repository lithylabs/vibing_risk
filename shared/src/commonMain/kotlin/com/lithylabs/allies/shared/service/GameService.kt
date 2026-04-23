package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

class GameService(
    private val gameStore: GameStore,
    private val updateSubscriptionHub: UpdateSubscriptionHub,
) {
    fun createGame(
        gameId: String,
        playerIds: List<Int>,
        playerControllers: Map<Int, PlayerController>,
        mapConfig: MapConfig,
        initialTroopsPerPlayer: Int = 0,
    ): GameEntity {
        val resolvedInitialTroopsPerPlayer = initialTroopsPerPlayer.takeIf { it > 0 }
            ?: GameLogic.initialTroopsPerPlayer(playerIds.size)
        val initialGameState = GameLogic.initializeBoard(
            mapConfig = mapConfig,
            playerIds = playerIds,
            playerControllers = playerControllers,
            initialTroopsPerPlayer = resolvedInitialTroopsPerPlayer,
            random = Random(gameId.hashCode()),
        )
        val game = GameEntity(
            id = gameId,
            mapConfig = mapConfig,
            initialGameState = initialGameState,
            steps = GameMgr.createGame(initialGameState),
        )
        gameStore.storeGame(game)
        return game
    }

    fun submitAction(
        gameId: String,
        action: GameAction,
        continueAiTurns: Boolean = true,
        publishSubmittedSteps: Boolean = true,
        publishAiSteps: Boolean = true,
    ): SubmitActionResult {
        val game = gameStore.getGame(gameId)
        val submitResult = GameMgr.submitAction(
            existingSteps = game.steps,
            mapConfig = game.mapConfig,
            gameId = gameId,
            action = action,
            continueAiTurns = continueAiTurns,
        )
        val actionStep = submitResult.actionStep
        val aiSteps = submitResult.aiSteps
        val newSteps = listOf(actionStep) + aiSteps
        val updatedGame = game.copy(
            steps = game.steps + newSteps,
        )
        gameStore.storeGame(updatedGame)
        val subscribedPlayerIds = updateSubscriptionHub.subscribedPlayerIds(gameId)
        if (subscribedPlayerIds.isNotEmpty()) {
            if (publishSubmittedSteps) {
                updateSubscriptionHub.sendToGameSubscribers(
                    gameId = gameId,
                    updates = GameMgr.toPlayerUpdates(
                        steps = listOf(actionStep),
                        playerIds = subscribedPlayerIds.toList(),
                    ),
                )
            }
            if (publishAiSteps && aiSteps.isNotEmpty()) {
                updateSubscriptionHub.sendToGameSubscribers(
                    gameId = gameId,
                    updates = GameMgr.toPlayerUpdates(
                        steps = aiSteps,
                        playerIds = subscribedPlayerIds.toList(),
                    ),
                )
            }
        }

        return SubmitActionResult(
            actionStep = actionStep,
            aiSteps = aiSteps,
        )
    }
}

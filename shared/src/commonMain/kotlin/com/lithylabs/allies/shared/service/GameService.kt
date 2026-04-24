package com.lithylabs.allies.shared.service

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

class GameService(
    private val gameStore: GameStore,
    private val serverEventBus: ServerEventBus,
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
        val initialSteps = GameMgr.createGame(initialGameState)
        val game = GameEntity(
            id = gameId,
            initialGameState = initialGameState,
            currentGameState = initialSteps.lastOrNull()?.gameState ?: initialGameState,
            nextActionIndex = initialSteps.maxOfOrNull { it.action.actionIndex + 1 } ?: 0,
        )
        gameStore.createGame(
            game = game,
            steps = initialSteps.map { step -> step.toEntity(gameId) },
        )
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
        val existingSteps = gameStore.getSteps(gameId).map(GameStepEntity::step)
        val submitResult = GameMgr.submitAction(
            existingSteps = existingSteps,
            mapConfig = DefaultMapConfig.value,
            gameId = gameId,
            action = action,
            continueAiTurns = continueAiTurns,
        )
        val actionStep = submitResult.actionStep
        val aiSteps = submitResult.aiSteps
        val newSteps = listOf(actionStep) + aiSteps
        gameStore.appendSteps(
            gameId = gameId,
            steps = newSteps.map { step -> step.toEntity(gameId) },
        )
        val updatedGame = game.copy(
            currentGameState = newSteps.lastOrNull()?.gameState ?: game.gameState,
            nextActionIndex = newSteps.maxOfOrNull { it.action.actionIndex + 1 } ?: game.nextActionIndex,
        )
        gameStore.updateGame(updatedGame)
        val nonAiPlayerIds = game.gameState.playerOrder.filter { playerId ->
            game.gameState.players.getValue(playerId).playerType == PlayerType.Human
        }
        if (publishSubmittedSteps) {
            serverEventBus.publishToGame(
                gameId = gameId,
                updates = GameMgr.toPlayerUpdates(
                    steps = listOf(actionStep),
                    playerIds = nonAiPlayerIds,
                ),
            )
        }
        if (publishAiSteps && aiSteps.isNotEmpty()) {
            serverEventBus.publishToGame(
                gameId = gameId,
                updates = GameMgr.toPlayerUpdates(
                    steps = aiSteps,
                    playerIds = nonAiPlayerIds,
                ),
            )
        }

        return SubmitActionResult(
            actionStep = actionStep,
            aiSteps = aiSteps,
        )
    }
}

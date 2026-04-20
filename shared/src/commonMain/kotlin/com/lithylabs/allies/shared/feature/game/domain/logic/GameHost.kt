package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.ai.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.host.store.*
import com.lithylabs.allies.shared.game.model.*

object GameHost {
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
        )
        return GameEntity(
            id = gameId,
            initialGameState = initialGameState,
            steps = buildSteps(
                initialGameState = initialGameState,
                actions = GameLogic.initialActions(initialGameState),
            ),
        )
    }

    fun submitAction(
        game: GameEntity,
        mapConfig: MapConfig,
        action: GameAction,
    ): GameHostResult {
        val applied = applyAction(game, mapConfig, action)
        if (applied.result is GameActionResult.Rejected) {
            return applied
        }

        val humanResolvedAction = (applied.result as GameActionResult.Accepted).resolvedAction
        val completedGame = continueAiTurns(applied.game, mapConfig)
        return GameHostResult(
            game = completedGame,
            result = GameActionResult.Accepted(
                resolvedAction = humanResolvedAction,
            ),
        )
    }

    private fun continueAiTurns(
        startGame: GameEntity,
        mapConfig: MapConfig,
    ): GameEntity {
        var game = startGame
        var processedAiActions = 0

        while (isCurrentPlayerAi(game.gameState)) {
            check(processedAiActions < MAX_AI_ACTIONS_PER_SUBMISSION) {
                "AI processing exceeded $MAX_AI_ACTIONS_PER_SUBMISSION actions."
            }

            val action = when (val step = RandomAi.nextStep(
                gameState = game.gameState,
                mapConfig = mapConfig,
                actionHistory = game.actions,
            )) {
                is RandomAiStep.ApplyAction -> step.action
                RandomAiStep.EndTurn -> GameAction.EndTurn(GameLogic.nextActionIndex(game.actions))
            }

            val actionCountBeforeSubmit = game.actions.size
            val applied = applyAction(game, mapConfig, action)
            if (applied.result is GameActionResult.Rejected) {
                return game
            }
            game = applied.game
            processedAiActions += game.actions.size - actionCountBeforeSubmit
        }

        return game
    }

    private fun applyAction(
        game: GameEntity,
        mapConfig: MapConfig,
        action: GameAction,
    ): GameHostResult {
        val currentGameState = game.gameState
        val turnPlayerId = currentGameState.currentPlayerId
        return runCatching {
            when (action) {
                is GameAction.EndTurn -> GameLogic.endTurnWithActions(
                    gameState = currentGameState,
                    mapConfig = mapConfig,
                    actionHistory = game.actions,
                )

                else -> GameLogic.applyActionWithActions(
                    gameState = currentGameState,
                    mapConfig = mapConfig,
                    action = action,
                    actionHistory = game.actions,
                )
            }
        }.fold(
            onSuccess = { applied ->
                val resolvedActions = applied.actions.map { resolvedAction ->
                    resolvedAction.withPlayerId(turnPlayerIdFor(resolvedAction, turnPlayerId))
                }
                val updatedGame = game.copy(
                    steps = game.steps + buildSteps(
                        initialGameState = currentGameState,
                        actions = resolvedActions,
                    ),
                )
                GameHostResult(
                    game = updatedGame,
                    result = GameActionResult.Accepted(
                        resolvedAction = resolvedActions.lastOrNull(),
                    ),
                )
            },
            onFailure = { error ->
                GameHostResult(
                    game = game,
                    result = GameActionResult.Rejected(
                        reason = error.message ?: "Invalid action.",
                    ),
                )
            },
        )
    }

    private fun isCurrentPlayerAi(gameState: GameState): Boolean {
        val currentState = GameLogic.projectCurrentState(gameState)
        return gameState.players.getValue(currentState.playerId).playerType == PlayerType.AI
    }

    private fun turnPlayerIdFor(action: GameAction, currentTurnPlayerId: Int): Int =
        when (action) {
            is GameAction.StartGame,
            is GameAction.StartTurn -> action.playerId
            else -> currentTurnPlayerId
        }

    private fun buildSteps(
        initialGameState: GameState,
        actions: List<GameAction>,
    ): List<GameStep> =
        actions.mapIndexed { index, action ->
            GameStep(
                action = action,
                gameState = GameLogic.projectActions(
                    initialGameState = initialGameState,
                    actions = actions.take(index + 1),
                ),
            )
        }

    private const val MAX_AI_ACTIONS_PER_SUBMISSION = 500
}

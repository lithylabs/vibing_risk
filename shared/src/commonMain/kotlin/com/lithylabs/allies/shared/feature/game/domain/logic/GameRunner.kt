package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*

/**
 * Runs game timelines by applying submitted player actions and any automatic AI follow-up actions.
 *
 * The runner coordinates deterministic randomness and action execution, but leaves validation and
 * state transitions to [GameLogic].
 */
object GameRunner {
    fun submitAction(
        currentGameState: GameState,
        previousAction: GameAction?,
        mapConfig: MapConfig,
        gameId: String,
        action: GameAction,
        continueAiTurns: Boolean = true,
    ): SubmitActionResult {
        val random = Random(seedFor(gameId, action.actionIndex))
        val playerAction = applyAction(
            currentGameState = currentGameState,
            previousAction = previousAction,
            mapConfig = mapConfig,
            action = action,
            random = random,
        )
        val aiActions = if (continueAiTurns) {
            runAiActionsAfter(
                currentGameState = playerAction.gameState,
                previousAction = playerAction.action,
                mapConfig = mapConfig,
                random = random,
            )
        } else {
            emptyList()
        }
        return SubmitActionResult(
            playerAction = playerAction,
            aiActions = aiActions,
        )
    }

    private fun runAiActionsAfter(
        currentGameState: GameState,
        previousAction: GameAction?,
        mapConfig: MapConfig,
        random: Random,
    ): List<AppliedGameAction> {
        var currentGameState = currentGameState
        var previousAction = previousAction
        val aiActions = mutableListOf<AppliedGameAction>()
        var processedAiActions = 0
        var aiPlayerId: String? = null
        val aiActionsThisTurn = mutableListOf<GameAction>()

        while (isCurrentPlayerAi(currentGameState)) {
            if (processedAiActions >= MAX_AI_ACTIONS_PER_SUBMISSION) {
                ErrorCode.GAME_AI_ACTION_LIMIT.raise("maxActions" to MAX_AI_ACTIONS_PER_SUBMISSION)
            }

            val currentPlayerId = GameProjector.projectCurrentState(currentGameState).currentPlayerId
            if (currentPlayerId != aiPlayerId) {
                aiPlayerId = currentPlayerId
                aiActionsThisTurn.clear()
            }
            val ai = currentGameState.player(currentPlayerId).controller.ai
                ?: ErrorCode.GAME_CURRENT_PLAYER_NOT_AI.raise("playerId" to currentPlayerId)
            val action = ai.nextAction(
                gameState = currentGameState,
                mapConfig = mapConfig,
                random = random,
                aiActionsThisTurn = aiActionsThisTurn,
            )

            val applied = applyAction(
                currentGameState = currentGameState,
                previousAction = previousAction,
                mapConfig = mapConfig,
                action = action,
                random = random,
            )
            currentGameState = applied.gameState
            previousAction = applied.action
            aiActions += applied
            aiActionsThisTurn += applied.action
            processedAiActions += 1
        }

        return aiActions
    }

    private fun applyAction(
        currentGameState: GameState,
        previousAction: GameAction?,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random,
    ): AppliedGameAction {
        val turnPlayerId = currentGameState.currentPlayerId
        val applied = GameLogic.applyAction(
            gameState = currentGameState,
            mapConfig = mapConfig,
            action = action,
            random = random,
            previousAction = previousAction,
        )
        val resolvedAction = applied.action.withPlayerId(turnPlayerIdFor(applied.action, turnPlayerId))
        return applied.copy(action = resolvedAction)
    }

    private fun isCurrentPlayerAi(gameState: GameState): Boolean {
        val currentState = GameProjector.projectCurrentState(gameState)
        val activePlayerCount = currentState.map.values
            .map { country -> country.ownerId }
            .toSet()
            .size
        return activePlayerCount > 1 && gameState.player(currentState.currentPlayerId).controller.isAi()
    }

    private fun turnPlayerIdFor(action: GameAction, currentTurnPlayerId: String): String =
        when (action) {
            is GameAction.StartGame -> action.playerId
            else -> currentTurnPlayerId
        }

    private fun seedFor(gameId: String, actionIndex: Int): Int =
        "$gameId:$actionIndex".hashCode()

    private const val MAX_AI_ACTIONS_PER_SUBMISSION = 500
}

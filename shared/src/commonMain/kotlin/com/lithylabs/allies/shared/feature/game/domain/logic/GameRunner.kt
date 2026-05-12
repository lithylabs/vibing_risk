package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*

/**
 * Runs game timelines by applying submitted player actions and any automatic AI follow-up actions.
 *
 * The runner coordinates deterministic randomness and step creation, but leaves validation and
 * state transitions to [GameLogic].
 */
object GameRunner {
    fun submitAction(
        latestStep: GameStep,
        mapConfig: MapConfig,
        gameId: String,
        action: GameAction,
        continueAiTurns: Boolean = true,
    ): SubmitActionResult {
        val random = Random(seedFor(gameId, action.actionIndex))
        val actionStep = applyAction(
            currentGameState = latestStep.gameState,
            previousAction = latestStep.action,
            mapConfig = mapConfig,
            action = action,
            random = random,
        )
        val aiSteps = if (continueAiTurns) {
            runAiActionsAfter(
                latestStep = actionStep,
                mapConfig = mapConfig,
                random = random,
            )
        } else {
            emptyList()
        }
        return SubmitActionResult(
            actionStep = actionStep,
            aiSteps = aiSteps,
        )
    }

    private fun runAiActionsAfter(
        latestStep: GameStep,
        mapConfig: MapConfig,
        random: Random,
    ): List<GameStep> {
        var latestStep = latestStep
        val aiSteps = mutableListOf<GameStep>()
        var processedAiActions = 0
        var aiPlayerId: String? = null
        val aiActionsThisTurn = mutableListOf<GameAction>()

        while (isCurrentPlayerAi(latestStep.gameState)) {
            if (processedAiActions >= MAX_AI_ACTIONS_PER_SUBMISSION) {
                ErrorCode.GAME_AI_ACTION_LIMIT.raise("maxActions" to MAX_AI_ACTIONS_PER_SUBMISSION)
            }

            val gameState = latestStep.gameState
            val currentPlayerId = GameProjector.projectCurrentState(gameState).currentPlayerId
            if (currentPlayerId != aiPlayerId) {
                aiPlayerId = currentPlayerId
                aiActionsThisTurn.clear()
            }
            val ai = gameState.player(currentPlayerId).controller.ai
                ?: ErrorCode.GAME_CURRENT_PLAYER_NOT_AI.raise("playerId" to currentPlayerId)
            val action = ai.nextAction(
                gameState = gameState,
                mapConfig = mapConfig,
                random = random,
                aiActionsThisTurn = aiActionsThisTurn,
            )

            val step = applyAction(
                currentGameState = gameState,
                previousAction = latestStep.action,
                mapConfig = mapConfig,
                action = action,
                random = random,
            )
            latestStep = step
            aiSteps += step
            aiActionsThisTurn += step.action
            processedAiActions += 1
        }

        return aiSteps
    }

    private fun applyAction(
        currentGameState: GameState,
        previousAction: GameAction?,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random,
    ): GameStep {
        val turnPlayerId = currentGameState.currentPlayerId
        val step = GameLogic.applyAction(
            gameState = currentGameState,
            mapConfig = mapConfig,
            action = action,
            random = random,
            previousAction = previousAction,
        )
        val resolvedAction = step.action.withPlayerId(turnPlayerIdFor(step.action, turnPlayerId))
        return step.copy(action = resolvedAction)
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

package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.ai.*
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
    fun createGame(
        initialGameState: GameState,
    ): List<GameStep> =
        buildSteps(
            initialGameState = initialGameState,
            actions = GameLogic.initialActions(initialGameState),
        )

    fun submitAction(
        existingSteps: List<GameStep>,
        mapConfig: MapConfig,
        gameId: String,
        action: GameAction,
        continueAiTurns: Boolean = true,
    ): SubmitActionResult {
        val random = Random(seedFor(gameId, action.actionIndex))
        val actionStep = applyAction(
            currentGameState = existingSteps.last().gameState,
            actionHistory = existingSteps.map(GameStep::action),
            mapConfig = mapConfig,
            action = action,
            random = random,
        )
        val aiSteps = if (continueAiTurns) {
            runAiActionsAfter(
                existingSteps = existingSteps + actionStep,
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

    fun previewAction(
        latestStep: GameStep,
        mapConfig: MapConfig,
        gameId: String,
        action: GameAction,
    ): GameStep {
        val random = Random(seedFor(gameId, action.actionIndex))
        return applyAction(
            currentGameState = latestStep.gameState,
            actionHistory = listOf(latestStep.action),
            mapConfig = mapConfig,
            action = action,
            random = random,
        )
    }

    private fun runAiActionsAfter(
        existingSteps: List<GameStep>,
        mapConfig: MapConfig,
        random: Random,
    ): List<GameStep> {
        var steps = existingSteps
        val aiSteps = mutableListOf<GameStep>()
        var processedAiActions = 0

        while (isCurrentPlayerAi(steps.last().gameState)) {
            if (processedAiActions >= MAX_AI_ACTIONS_PER_SUBMISSION) {
                ErrorCode.GAME_AI_ACTION_LIMIT.raise("maxActions" to MAX_AI_ACTIONS_PER_SUBMISSION)
            }

            val gameState = steps.last().gameState
            val currentPlayerId = GameLogic.projectCurrentState(gameState).currentPlayerId
            val ai = gameState.player(currentPlayerId).controller.ai
                ?: ErrorCode.GAME_CURRENT_PLAYER_NOT_AI.raise("playerId" to currentPlayerId)
            val action = when (val step = ai.nextStep(
                gameState = gameState,
                mapConfig = mapConfig,
                random = random,
                actionHistory = steps.map(GameStep::action),
            )) {
                is RandomAiStep.ApplyAction -> step.action
                RandomAiStep.EndTurn -> GameAction.EndTurn(GameLogic.nextActionIndex(steps.map(GameStep::action)))
            }

            val step = applyAction(
                currentGameState = gameState,
                actionHistory = steps.map(GameStep::action),
                mapConfig = mapConfig,
                action = action,
                random = random,
            )
            steps = steps + step
            aiSteps += step
            processedAiActions += 1
        }

        return aiSteps
    }

    private fun applyAction(
        currentGameState: GameState,
        actionHistory: List<GameAction>,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random,
    ): GameStep {
        val turnPlayerId = currentGameState.currentPlayerId
        val applied = when (action) {
            is GameAction.EndTurn -> GameLogic.endTurnWithActions(
                gameState = currentGameState,
                mapConfig = mapConfig,
                random = random,
            )

            else -> GameLogic.applyActionWithActions(
                gameState = currentGameState,
                mapConfig = mapConfig,
                action = action,
                random = random,
                actionHistory = actionHistory,
            )
        }
        val appliedAction = applied.actions.single()
        val resolvedAction = appliedAction.withPlayerId(turnPlayerIdFor(appliedAction, turnPlayerId))
        return applied.steps.single().copy(action = resolvedAction)
    }

    private fun isCurrentPlayerAi(gameState: GameState): Boolean {
        val currentState = GameLogic.projectCurrentState(gameState)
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

    private fun seedFor(gameId: String, actionIndex: Int): Int =
        "$gameId:$actionIndex".hashCode()

    private const val MAX_AI_ACTIONS_PER_SUBMISSION = 500
}

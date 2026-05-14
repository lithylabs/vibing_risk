package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

/**
 * Owns gameplay action processing for authoritative and optimistic submit flows.
 *
 * This service is the boundary between persistence and game rules: it loads the current game,
 * applies a submitted action, optionally continues AI turns, and persists accepted progress.
 * Clients that need a non-persistent prediction use [previewAction], which applies one action
 * through the same rule path without saving or advancing AI.
 */
class GamePlayService(
    private val gameStore: GameStore,
    private val mapConfigForGame: (String) -> MapConfig,
) {
    /**
     * Applies and persists a submitted action, then optionally persists AI follow-up actions.
     */
    fun submitAction(
        gameId: String,
        action: GameAction,
        continueAiTurns: Boolean = true,
    ): GamePlayResult {
        val game = gameStore.getGame(gameId)
        val latestAction = gameStore.getLatestAction(gameId)?.action
            ?: ErrorCode.GAME_NOT_FOUND.raise("gameId" to gameId)
        val mapConfig = mapConfigForGame(gameId)
        val result = applyAction(
            currentGameState = game.currentGameState,
            previousAction = latestAction,
            mapConfig = mapConfig,
            gameId = gameId,
            action = action,
            continueAiTurns = continueAiTurns,
        )
        appendActionsAndUpdateGame(
            game = game,
            appliedActions = listOf(result.submittedAction),
        ).also { acceptedActionGame ->
            if (result.aiActions.isNotEmpty()) {
                appendActionsAndUpdateGame(
                    game = acceptedActionGame,
                    appliedActions = result.aiActions,
                )
            }
        }
        return result
    }

    /**
     * Applies one action without persistence or AI continuation for optimistic UI previews.
     */
    fun previewAction(
        currentGameState: GameState,
        previousAction: GameAction?,
        mapConfig: MapConfig,
        gameId: String,
        action: GameAction,
    ): AppliedGameAction =
        applySingleAction(
            gameState = currentGameState,
            previousAction = previousAction,
            mapConfig = mapConfig,
            action = action,
            random = randomFor(gameId, action.actionIndex),
        )

    private fun applyAction(
        currentGameState: GameState,
        previousAction: GameAction?,
        mapConfig: MapConfig,
        gameId: String,
        action: GameAction,
        continueAiTurns: Boolean,
    ): GamePlayResult {
        val random = randomFor(gameId, action.actionIndex)
        val submittedAction = applySingleAction(
            gameState = currentGameState,
            previousAction = previousAction,
            mapConfig = mapConfig,
            action = action,
            random = random,
        )
        val aiActions = if (continueAiTurns) {
            runAiActionsAfter(
                currentGameState = submittedAction.gameState,
                previousAction = submittedAction.action,
                mapConfig = mapConfig,
                random = random,
            )
        } else {
            emptyList()
        }
        return GamePlayResult(
            submittedAction = submittedAction,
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

            val applied = applySingleAction(
                gameState = currentGameState,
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

    /**
     * Applies one action and stamps the resolved action with the player whose turn produced it.
     */
    private fun applySingleAction(
        gameState: GameState,
        previousAction: GameAction?,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random,
    ): AppliedGameAction {
        val turnPlayerId = gameState.currentPlayerId
        val applied = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = mapConfig,
            action = action,
            random = random,
            previousAction = previousAction,
        )
        return applied.copy(
            action = applied.action.withPlayerId(
                when (applied.action) {
                    is GameAction.StartGame -> applied.action.playerId
                    else -> turnPlayerId
                }
            )
        )
    }

    private fun appendActionsAndUpdateGame(
        game: GameEntity,
        appliedActions: List<AppliedGameAction>,
    ): GameEntity {
        val actions = appliedActions.map { applied -> applied.action.toEntity(game.id) }
        val latestAppliedAction = appliedActions.lastOrNull()
        val updatedGame = game.copy(
            lastActionIndex = latestAppliedAction?.action?.actionIndex ?: game.lastActionIndex,
            currentGameState = latestAppliedAction?.gameState ?: game.currentGameState,
        )
        gameStore.saveProgress(
            expectedLastActionIndex = game.lastActionIndex,
            game = updatedGame,
            actions = actions,
        )
        return updatedGame
    }

    private fun isCurrentPlayerAi(gameState: GameState): Boolean {
        val currentState = GameProjector.projectCurrentState(gameState)
        val activePlayerCount = currentState.map.values
            .map { country -> country.ownerId }
            .toSet()
            .size
        return activePlayerCount > 1 && gameState.player(currentState.currentPlayerId).controller.isAi()
    }

    private fun randomFor(gameId: String, actionIndex: Int): Random =
        Random("$gameId:$actionIndex".hashCode())

    private companion object {
        const val MAX_AI_ACTIONS_PER_SUBMISSION = 500
    }
}

/**
 * Result of one submitted action plus any AI actions produced before control returns to a human.
 */
data class GamePlayResult(
    val submittedAction: AppliedGameAction,
    val aiActions: List<AppliedGameAction>,
)

package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.ai.*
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
    private val aiMemoryStore: AiMemoryStore = InMemoryAiMemoryStore(),
    private val aiForController: (PlayerController, AiConfig) -> Ai? = { controller, config ->
        controller.createAi(config)
    },
    private val fallbackAiFactory: (AiConfig) -> Ai = RandomAi::create,
    private val debugStopOnAiFailure: Boolean = true,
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
        val submittedActions = listOf(result.submittedAction)
        val acceptedActionGame = appendActionsAndUpdateGame(
            game = game,
            appliedActions = submittedActions,
        )
        if (result.aiActions.isNotEmpty()) {
            appendActionsAndUpdateGame(
                game = acceptedActionGame,
                appliedActions = result.aiActions,
            )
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
    ): AppliedGameAction {
        val random = randomFor(gameId, action.actionIndex)
        return GameLogic.applyAction(
            gameState = currentGameState,
            mapConfig = mapConfig,
            action = action,
            random = random,
            previousAction = previousAction,
        )
    }

    private fun applyAction(
        currentGameState: GameState,
        previousAction: GameAction?,
        mapConfig: MapConfig,
        gameId: String,
        action: GameAction,
        continueAiTurns: Boolean,
    ): GamePlayResult {
        val random = randomFor(gameId, action.actionIndex)
        val submittedAction = GameLogic.applyAction(
            gameState = currentGameState,
            mapConfig = mapConfig,
            action = action,
            random = random,
            previousAction = previousAction,
        )
        val aiActions = if (continueAiTurns) {
            runAis(
                currentGameState = submittedAction.gameState,
                previousAction = submittedAction.action,
                mapConfig = mapConfig,
                gameId = gameId,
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

    private fun runAis(
        currentGameState: GameState,
        previousAction: GameAction?,
        mapConfig: MapConfig,
        gameId: String,
        random: Random,
    ): List<AppliedGameAction> {
        var currentGameState = currentGameState
        var previousAction = previousAction
        val aiActions = mutableListOf<AppliedGameAction>()

        while (isCurrentPlayerAi(currentGameState)) {
            val result = playAi(
                currentGameState = currentGameState,
                previousAction = previousAction,
                mapConfig = mapConfig,
                gameId = gameId,
                random = random,
                remainingActionBudget = MAX_AI_ACTIONS_PER_SUBMISSION - aiActions.size,
            )
            if (result.actions.isEmpty()) {
                ErrorCode.GAME_AI_ACTION_LIMIT.raise("maxActions" to MAX_AI_ACTIONS_PER_SUBMISSION)
            }
            aiActions += result.actions
            currentGameState = result.currentGameState
            previousAction = result.previousAction
            if (result.aiFailed) {
                break
            }
        }

        return aiActions
    }

    private fun playAi(
        currentGameState: GameState,
        previousAction: GameAction?,
        mapConfig: MapConfig,
        gameId: String,
        random: Random,
        remainingActionBudget: Int,
    ): AiPlayResult {
        if (remainingActionBudget <= 0) {
            ErrorCode.GAME_AI_ACTION_LIMIT.raise("maxActions" to MAX_AI_ACTIONS_PER_SUBMISSION)
        }

        val startingGameState = currentGameState
        val startingPreviousAction = previousAction
        val playerId = GameProjector.projectCurrentState(startingGameState).currentPlayerId
        val controller = startingGameState.player(playerId).controller
        val config = AiConfig(
            gameId = gameId,
            playerId = playerId,
            mapConfig = mapConfig,
            random = random,
        )
        return runCatching {
            val ai = aiForController(controller, config)
                ?: ErrorCode.GAME_CURRENT_PLAYER_NOT_AI.raise("playerId" to playerId)
            playAiWith(
                ai = ai,
                currentGameState = startingGameState,
                previousAction = startingPreviousAction,
                mapConfig = mapConfig,
                gameId = gameId,
                random = random,
                remainingActionBudget = remainingActionBudget,
                playerId = playerId,
            )
        }.getOrElse { error ->
            logAiFailure(
                gameId = gameId,
                playerId = playerId,
                controller = controller,
                currentGameState = startingGameState,
                previousAction = startingPreviousAction,
                error = error,
            )
            if (debugStopOnAiFailure) {
                throw error
            }
            val fallbackAi = fallbackAiFactory(config)
            playAiWith(
                ai = fallbackAi,
                currentGameState = startingGameState,
                previousAction = startingPreviousAction,
                mapConfig = mapConfig,
                gameId = gameId,
                random = random,
                remainingActionBudget = remainingActionBudget,
                playerId = playerId,
            )
        }
    }

    private fun playAiWith(
        ai: Ai,
        currentGameState: GameState,
        previousAction: GameAction?,
        mapConfig: MapConfig,
        gameId: String,
        random: Random,
        remainingActionBudget: Int,
        playerId: String,
    ): AiPlayResult {
        val actionHistory = mutableListOf<GameAction>()
        previousAction?.let(actionHistory::add)
        seedAi(
            ai = ai,
            gameId = gameId,
            gameState = currentGameState,
            previousAction = previousAction,
            actionHistory = actionHistory,
        )

        var updatedGameState = currentGameState
        var latestAction = previousAction
        val actions = mutableListOf<AppliedGameAction>()

        val firstAction = ai.firstAction()
        val firstApplyResult = applyAiAction(
            gameState = updatedGameState,
            mapConfig = mapConfig,
            action = firstAction,
            random = random,
            previousAction = latestAction,
        )
        val firstApplied = firstApplyResult.action
        actions += firstApplied
        if (firstApplyResult.failed) {
            return AiPlayResult(
                currentGameState = updatedGameState,
                previousAction = latestAction,
                actions = actions,
                aiFailed = true,
            )
        }
        updatedGameState = firstApplied.gameState
        latestAction = firstApplied.action

        while (isCurrentPlayerAi(updatedGameState) && updatedGameState.currentPlayerId == playerId) {
            if (actions.size >= remainingActionBudget) {
                ErrorCode.GAME_AI_ACTION_LIMIT.raise("maxActions" to MAX_AI_ACTIONS_PER_SUBMISSION)
            }

            val lastAction = latestAction
                ?: ErrorCode.GAME_CURRENT_PLAYER_NOT_AI.raise("playerId" to playerId)
            val nextAction = ai.nextAction(
                gameState = updatedGameState,
                lastAction = lastAction,
            )
            val applyResult = applyAiAction(
                gameState = updatedGameState,
                mapConfig = mapConfig,
                action = nextAction,
                random = random,
                previousAction = latestAction,
            )
            val applied = applyResult.action
            actions += applied
            if (applyResult.failed) {
                return AiPlayResult(
                    currentGameState = updatedGameState,
                    previousAction = latestAction,
                    actions = actions,
                    aiFailed = true,
                )
            }
            updatedGameState = applied.gameState
            latestAction = applied.action
        }

        val memory = ai.exportMemory()
        if (memory != null) {
            aiMemoryStore.saveMemory(
                gameId = gameId,
                playerId = playerId,
                memory = memory,
            )
        }
        return AiPlayResult(
            currentGameState = updatedGameState,
            previousAction = latestAction,
            actions = actions,
        )
    }

    private fun applyAiAction(
        gameState: GameState,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random,
        previousAction: GameAction?,
    ): AiApplyResult =
        try {
            AiApplyResult(
                action = GameLogic.applyAction(
                    gameState = gameState,
                    mapConfig = mapConfig,
                    action = action,
                    random = random,
                    previousAction = previousAction,
                ),
                failed = false,
            )
        } catch (error: Throwable) {
            if (!debugStopOnAiFailure) {
                throw error
            }
            println(
                "AI action failed. Persisting attempted action for debug. " +
                    "phase=${gameState.phase}, nextActionIndex=${gameState.nextActionIndex}, " +
                    "action=$action, previousAction=$previousAction, error=${error.message}"
            )
            error.printStackTrace()
            AiApplyResult(
                action = AppliedGameAction(
                    action = action,
                    gameState = gameState,
                ),
                failed = true,
            )
        }

    private fun logAiFailure(
        gameId: String,
        playerId: String,
        controller: PlayerController,
        currentGameState: GameState,
        previousAction: GameAction?,
        error: Throwable,
    ) {
        val response = if (debugStopOnAiFailure) {
            "Stopping AI processing for debug."
        } else {
            "Falling back to RandomAi."
        }
        println(
            "AI failed. $response " +
                "gameId=$gameId, playerId=$playerId, controller=$controller, " +
                "phase=${currentGameState.phase}, nextActionIndex=${currentGameState.nextActionIndex}, " +
                "previousAction=$previousAction, error=${error.message}"
        )
        error.printStackTrace()
    }

    private fun seedAi(
        ai: Ai,
        gameId: String,
        gameState: GameState,
        previousAction: GameAction?,
        actionHistory: MutableList<GameAction>,
    ) {
        val historyIndex = ai.getActionHistoryIndex()
        val requestedHistory = if (historyIndex == null) {
            emptyList()
        } else {
            val latestActionIndex = (gameState.nextActionIndex - 1).coerceAtLeast(0)
            ensureActionHistoryAfter(
                gameId = gameId,
                afterActionIndex = historyIndex,
                actionHistory = actionHistory,
                latestActionIndex = latestActionIndex,
            )
            actionHistory
                .filter { action -> action.actionIndex > historyIndex }
                .sortedBy(GameAction::actionIndex)
        }
        val seed = AiSeed(
            gameState = gameState,
            lastAction = previousAction,
            memory = aiMemoryStore.getMemory(
                gameId = gameId,
                playerId = gameState.currentPlayerId,
            ),
            actionHistory = requestedHistory,
        )
        ai.seed(seed)
    }

    private fun ensureActionHistoryAfter(
        gameId: String,
        afterActionIndex: Int,
        actionHistory: MutableList<GameAction>,
        latestActionIndex: Int,
    ) {
        if (hasAllActionsAfter(actionHistory, afterActionIndex, latestActionIndex)) {
            return
        }
        val storedActions = gameStore.getActionsAfter(
            gameId = gameId,
            afterActionIndex = afterActionIndex,
        )
        val storedGameActions = storedActions.map(GameActionEntity::action)
        actionHistory.addAll(storedGameActions)
        val uniqueActions = actionHistory
            .distinctBy(GameAction::actionIndex)
            .sortedBy(GameAction::actionIndex)
        actionHistory.clear()
        actionHistory.addAll(uniqueActions)
    }

    private fun hasAllActionsAfter(
        actionHistory: List<GameAction>,
        afterActionIndex: Int,
        latestActionIndex: Int,
    ): Boolean {
        if (latestActionIndex <= afterActionIndex) {
            return true
        }
        val knownActionIndices = actionHistory.mapTo(mutableSetOf(), GameAction::actionIndex)
        return (afterActionIndex + 1..latestActionIndex).all(knownActionIndices::contains)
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

private data class AiPlayResult(
    val currentGameState: GameState,
    val previousAction: GameAction?,
    val actions: List<AppliedGameAction>,
    val aiFailed: Boolean = false,
)

private data class AiApplyResult(
    val action: AppliedGameAction,
    val failed: Boolean,
)

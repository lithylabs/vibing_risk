package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.ai.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

object GameMgr {
    data class SubmitResult(
        val submittedSteps: List<GameStep>,
        val aiSteps: List<GameStep>,
    )

    fun convertToView(
        gameState: GameState,
        viewerPlayerId: Int,
    ): GameView =
        GameView(
            players = gameState.playerOrder.map { playerId ->
                val player = gameState.players.getValue(playerId)
                PlayerView(
                    id = player.id,
                    colorPaletteIndex = player.colorPaletteIndex,
                    playerType = player.playerType,
                    cardCount = gameState.cardHands[playerId].orEmpty().size,
                )
            },
            map = gameState.map.mapValues { (_, country) ->
                CountryView(
                    ownerId = country.ownerId,
                    troopCount = country.troopCount,
                )
            },
            turnIndex = gameState.turnIndex,
            roundNumber = gameState.roundNumber,
            currentPlayerId = gameState.currentPlayerId,
            phase = gameState.phase,
            resources = gameState.resources,
            resourceGain = gameState.resourceGain,
            nextCardTradeBonus = gameState.nextCardTradeBonus,
            visibleCards = gameState.cardHands[viewerPlayerId].orEmpty(),
        )

    fun toViewSteps(
        steps: List<GameStep>,
        viewerPlayerId: Int,
    ): List<GameViewStep> =
        steps.map { step ->
            GameViewStep(
                action = step.action,
                view = convertToView(step.gameState, viewerPlayerId),
            )
        }

    fun toPlayerUpdates(
        steps: List<GameStep>,
        playerIds: List<Int>,
    ): List<PlayerGameUpdate> =
        playerIds.map { playerId ->
            PlayerGameUpdate(
                playerId = playerId,
                steps = toViewSteps(steps, playerId),
            )
        }.filter { update -> update.steps.isNotEmpty() }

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
    ): SubmitResult {
        val random = Random(seedFor(gameId, action.actionIndex))
        val submittedSteps = submitPlayerAction(
            existingSteps = existingSteps,
            mapConfig = mapConfig,
            action = action,
            random = random,
        )
        val aiSteps = if (continueAiTurns) {
            continueAiActions(
                existingSteps = existingSteps + submittedSteps,
                mapConfig = mapConfig,
                random = random,
            )
        } else {
            emptyList()
        }
        return SubmitResult(
            submittedSteps = submittedSteps,
            aiSteps = aiSteps,
        )
    }

    fun appendResolvedActions(
        existingSteps: List<GameStep>,
        resolvedActions: List<GameAction>,
    ): List<GameStep> {
        if (resolvedActions.isEmpty()) {
            return existingSteps
        }
        return existingSteps + buildSteps(
            initialGameState = existingSteps.last().gameState,
            actions = resolvedActions,
        )
    }

    private fun continueAiTurns(
        startSteps: List<GameStep>,
        mapConfig: MapConfig,
        random: Random,
    ): List<GameStep> {
        var steps = startSteps
        var processedAiActions = 0

        while (isCurrentPlayerAi(steps.last().gameState)) {
            check(processedAiActions < MAX_AI_ACTIONS_PER_SUBMISSION) {
                "AI processing exceeded $MAX_AI_ACTIONS_PER_SUBMISSION actions."
            }

            val action = when (val step = RandomAi.nextStep(
                gameState = steps.last().gameState,
                mapConfig = mapConfig,
                random = random,
                actionHistory = steps.map(GameStep::action),
            )) {
                is RandomAiStep.ApplyAction -> step.action
                RandomAiStep.EndTurn -> GameAction.EndTurn(GameLogic.nextActionIndex(steps.map(GameStep::action)))
            }

            val actionCountBeforeSubmit = steps.size
            val applied = applyAction(steps, mapConfig, action, random)
            steps = steps + applied
            processedAiActions += steps.size - actionCountBeforeSubmit
        }

        return steps
    }

    private fun applyAction(
        existingSteps: List<GameStep>,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random,
    ): List<GameStep> {
        val currentGameState = existingSteps.last().gameState
        val actionHistory = existingSteps.map(GameStep::action)
        val turnPlayerId = currentGameState.currentPlayerId
        val applied = when (action) {
            is GameAction.EndTurn -> GameLogic.endTurnWithActions(
                gameState = currentGameState,
                mapConfig = mapConfig,
                random = random,
                actionHistory = actionHistory,
            )

            else -> GameLogic.applyActionWithActions(
                gameState = currentGameState,
                mapConfig = mapConfig,
                action = action,
                random = random,
                actionHistory = actionHistory,
            )
        }
        val resolvedActions = applied.actions.map { resolvedAction ->
            resolvedAction.withPlayerId(turnPlayerIdFor(resolvedAction, turnPlayerId))
        }
        return buildSteps(
            initialGameState = currentGameState,
            actions = resolvedActions,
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

    private fun seedFor(gameId: String, actionIndex: Int): Int =
        "$gameId:$actionIndex".hashCode()

    private fun submitPlayerAction(
        existingSteps: List<GameStep>,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random,
    ): List<GameStep> =
        applyAction(existingSteps, mapConfig, action, random)

    private fun continueAiActions(
        existingSteps: List<GameStep>,
        mapConfig: MapConfig,
        random: Random,
    ): List<GameStep> =
        continueAiTurns(existingSteps, mapConfig, random).drop(existingSteps.size)
}

package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.ai.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

object GameMgr {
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
        action: GameAction,
    ): List<GameStep> =
        continueAiTurns(existingSteps + applyAction(existingSteps, mapConfig, action), mapConfig)
            .drop(existingSteps.size)

    private fun continueAiTurns(
        startSteps: List<GameStep>,
        mapConfig: MapConfig,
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
                actionHistory = steps.map(GameStep::action),
            )) {
                is RandomAiStep.ApplyAction -> step.action
                RandomAiStep.EndTurn -> GameAction.EndTurn(GameLogic.nextActionIndex(steps.map(GameStep::action)))
            }

            val actionCountBeforeSubmit = steps.size
            val applied = applyAction(steps, mapConfig, action)
            steps = steps + applied
            processedAiActions += steps.size - actionCountBeforeSubmit
        }

        return steps
    }

    private fun applyAction(
        existingSteps: List<GameStep>,
        mapConfig: MapConfig,
        action: GameAction,
    ): List<GameStep> {
        val currentGameState = existingSteps.last().gameState
        val actionHistory = existingSteps.map(GameStep::action)
        val turnPlayerId = currentGameState.currentPlayerId
        val applied = when (action) {
            is GameAction.EndTurn -> GameLogic.endTurnWithActions(
                gameState = currentGameState,
                mapConfig = mapConfig,
                actionHistory = actionHistory,
            )

            else -> GameLogic.applyActionWithActions(
                gameState = currentGameState,
                mapConfig = mapConfig,
                action = action,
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
}

package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.ai.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*

object GameMgr {
    fun convertToView(
        gameState: GameState,
        viewerPlayerId: String,
    ): GameView =
        GameView(
            players = gameState.players.map { player ->
                PlayerView(
                    id = player.id,
                    colorPaletteIndex = player.colorPaletteIndex,
                    controller = player.controller,
                    cardCount = player.cards.size,
                    name = player.name,
                )
            },
            map = gameState.map.mapValues { (_, country) ->
                CountryView(
                    ownerId = country.ownerId,
                    troopCount = country.troopCount,
                    draftedTroops = country.draftedTroops,
                )
            },
            turnIndex = gameState.turnIndex,
            roundNumber = gameState.roundNumber,
            currentPlayerId = gameState.currentPlayerId,
            phase = gameState.phase,
            resources = gameState.playerResources,
            resourceGain = gameState.playerResourceGain,
            nextCardTradeBonus = gameState.nextCardTradeBonus,
            visibleCards = gameState.player(viewerPlayerId).cards,
            nextActionIndex = gameState.nextActionIndex,
            hasFortifiedThisTurn = gameState.playerFortified,
            conqueredCountryThisTurn = gameState.playerConquered,
        )

    fun toViewSteps(
        steps: List<GameStep>,
        viewerPlayerId: String,
    ): List<GameViewStep> =
        steps.map { step ->
            GameViewStep(
                action = step.action,
                view = convertToView(step.gameState, viewerPlayerId),
            )
        }

    fun toPlayerUpdates(
        steps: List<GameStep>,
        playerIds: List<String>,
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
    ): SubmitActionResult {
        val actionStep = submitPlayerAction(
            existingSteps = existingSteps,
            mapConfig = mapConfig,
            gameId = gameId,
            action = action,
        )
        val aiSteps = if (continueAiTurns) {
            continueAiActionsAfterSubmittedAction(
                existingSteps = existingSteps,
                mapConfig = mapConfig,
                gameId = gameId,
                action = action,
                actionStep = actionStep,
            )
        } else {
            emptyList()
        }
        return SubmitActionResult(
            actionStep = actionStep,
            aiSteps = aiSteps,
        )
    }

    fun submitPlayerAction(
        existingSteps: List<GameStep>,
        mapConfig: MapConfig,
        gameId: String,
        action: GameAction,
    ): GameStep {
        val random = Random(seedFor(gameId, action.actionIndex))
        return submitPlayerAction(
            existingSteps = existingSteps,
            mapConfig = mapConfig,
            action = action,
            random = random,
        )
    }

    fun continueAiActionsAfterSubmittedAction(
        existingSteps: List<GameStep>,
        mapConfig: MapConfig,
        gameId: String,
        action: GameAction,
        actionStep: GameStep,
    ): List<GameStep> {
        val random = Random(seedFor(gameId, actionStep.action.actionIndex))
        submitPlayerAction(
            existingSteps = existingSteps,
            mapConfig = mapConfig,
            action = action,
            random = random,
        )
        val startSteps = existingSteps + actionStep
        return continueAiActions(
            existingSteps = startSteps,
            mapConfig = mapConfig,
            random = random,
        )
    }

    fun submitAction(
        latestStep: GameStep,
        mapConfig: MapConfig,
        gameId: String,
        action: GameAction,
    ): GameStep {
        val random = Random(seedFor(gameId, action.actionIndex))
        return applyAction(
            latestStep = latestStep,
            mapConfig = mapConfig,
            action = action,
            random = random,
        ).single()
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
        return applied.steps.mapIndexed { index, step ->
            step.copy(action = resolvedActions[index])
        }
    }

    private fun applyAction(
        latestStep: GameStep,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random,
    ): List<GameStep> {
        val currentGameState = latestStep.gameState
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
                actionHistory = listOf(latestStep.action),
            )
        }
        val resolvedActions = applied.actions.map { resolvedAction ->
            resolvedAction.withPlayerId(turnPlayerIdFor(resolvedAction, turnPlayerId))
        }
        return applied.steps.mapIndexed { index, step ->
            step.copy(action = resolvedActions[index])
        }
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

    private const val MAX_AI_ACTIONS_PER_SUBMISSION = 500

    private fun seedFor(gameId: String, actionIndex: Int): Int =
        "$gameId:$actionIndex".hashCode()

    private fun submitPlayerAction(
        existingSteps: List<GameStep>,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random,
    ): GameStep =
        applyAction(existingSteps, mapConfig, action, random).single()

    private fun continueAiActions(
        existingSteps: List<GameStep>,
        mapConfig: MapConfig,
        random: Random,
    ): List<GameStep> =
        continueAiTurns(existingSteps, mapConfig, random).drop(existingSteps.size)
}

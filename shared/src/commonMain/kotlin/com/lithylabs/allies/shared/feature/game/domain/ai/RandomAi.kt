package com.lithylabs.allies.shared.feature.game.domain.ai

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*

object RandomAi {
    private const val MAX_ATTACKS_PER_TURN = 3

    fun playTurn(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random = Random.Default,
        actionHistory: List<GameAction> = emptyList(),
    ): GameState {
        val currentState = GameLogic.projectCurrentState(gameState)
        require(gameState.player(currentState.currentPlayerId).controller == PlayerController.RandomAi) {
            "Current player ${currentState.currentPlayerId} is not controlled by RandomAi."
        }

        val playerId = currentState.currentPlayerId
        var updatedState = gameState
        var updatedActions = actionHistory
        repeat(100) {
            if (GameLogic.projectCurrentState(updatedState).currentPlayerId != playerId) {
                return updatedState
            }
            val applied = applyStepWithActions(
                gameState = updatedState,
                mapConfig = mapConfig,
                step = nextStep(updatedState, mapConfig, random, updatedActions),
                random = random,
                actionHistory = updatedActions,
            )
            updatedState = applied.gameState
            updatedActions = updatedActions + applied.actions
        }
        return updatedState
    }

    fun nextStep(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random = Random.Default,
        actionHistory: List<GameAction> = emptyList(),
    ): RandomAiStep {
        val currentState = GameLogic.projectCurrentState(gameState)
        require(gameState.player(currentState.currentPlayerId).controller == PlayerController.RandomAi) {
            "Current player ${currentState.currentPlayerId} is not controlled by RandomAi."
        }

        return when (currentState.phase) {
            TurnPhase.Draft -> draftStep(gameState, currentState, random, actionHistory)
            TurnPhase.Attack -> attackStep(gameState, mapConfig, random, actionHistory)
            TurnPhase.Fortify -> RandomAiStep.EndTurn
        }
    }

    fun applyStepWithActions(
        gameState: GameState,
        mapConfig: MapConfig,
        step: RandomAiStep,
        random: Random = Random.Default,
        actionHistory: List<GameAction> = emptyList(),
    ): AppliedGameSteps = when (step) {
        is RandomAiStep.ApplyAction -> GameLogic.applyActionWithActions(
            gameState = gameState,
            mapConfig = mapConfig,
            action = step.action,
            random = random,
            actionHistory = actionHistory,
        )
        RandomAiStep.EndTurn -> GameLogic.endTurnWithActions(
            gameState = gameState,
            mapConfig = mapConfig,
            random = random,
        )
    }

    private fun draftStep(
        gameState: GameState,
        currentState: GameState,
        random: Random,
        actionHistory: List<GameAction>,
    ): RandomAiStep {
        if (GameLogic.currentPlayerCards(gameState).size >= GameLogic.FORCED_CARD_TRADE_HAND_SIZE) {
            val tradeableSet = randomTradeableSet(GameLogic.currentPlayerCards(gameState), random)
                ?: error("Random AI must trade cards but has no valid set.")
            return RandomAiStep.ApplyAction(
                GameAction.TradeCards(
                    actionIndex = GameLogic.nextActionIndex(actionHistory),
                    cardIds = tradeableSet.map { it.id },
                ),
            )
        }

        if (currentState.playerResources > 0) {
            val ownedCountryIds = currentState.map
                .filterValues { it.ownerId == currentState.currentPlayerId }
                .keys
                .toList()
            if (ownedCountryIds.isNotEmpty()) {
                return RandomAiStep.ApplyAction(
                    GameAction.AdjustDraftTroops(
                        actionIndex = GameLogic.nextActionIndex(actionHistory),
                        country = ownedCountryIds.random(random),
                        numberTroops = 1,
                    ),
                )
            }
        }

        return RandomAiStep.ApplyAction(GameAction.EndDraft(GameLogic.nextActionIndex(actionHistory)))
    }

    private fun attackStep(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random,
        actionHistory: List<GameAction>,
    ): RandomAiStep {
        val attacksThisTurn = actionHistory
            .drop(actionHistory.indexOfLast { it is GameAction.StartGame || it is GameAction.EndTurn }.coerceAtLeast(0))
            .count { it is GameAction.AttackCountry }
        val attack = if (attacksThisTurn < MAX_ATTACKS_PER_TURN) {
            randomAttack(gameState, mapConfig, random, actionHistory)
        } else {
            null
        }

        return if (attack == null) {
            RandomAiStep.ApplyAction(GameAction.EndAttack(GameLogic.nextActionIndex(actionHistory)))
        } else {
            RandomAiStep.ApplyAction(attack)
        }
    }

    private fun randomAttack(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random,
        actionHistory: List<GameAction>,
    ): GameAction.AttackCountry? {
        val currentState = GameLogic.projectCurrentState(gameState)
        val attacks = currentState.map
            .filterValues { it.ownerId == currentState.currentPlayerId && it.troopCount > 1 }
            .flatMap { (sourceCountryId, _) ->
                MapLogic.adjacentCountryIds(mapConfig, sourceCountryId)
                    .filter { targetCountryId -> currentState.map[targetCountryId]?.ownerId != currentState.currentPlayerId }
                    .map { targetCountryId -> sourceCountryId to targetCountryId }
            }
        val (sourceCountryId, targetCountryId) = attacks.randomOrNull(random) ?: return null
        return GameAction.AttackCountry(
            actionIndex = GameLogic.nextActionIndex(actionHistory),
            attackerCountry = sourceCountryId,
            defenderCountry = targetCountryId,
        )
    }

    private fun randomTradeableSet(
        cards: List<RiskCard>,
        random: Random,
    ): List<RiskCard>? {
        val tradeableSets = buildList {
            for (firstIndex in 0 until cards.size - 2) {
                for (secondIndex in firstIndex + 1 until cards.size - 1) {
                    for (thirdIndex in secondIndex + 1 until cards.size) {
                        val set = listOf(cards[firstIndex], cards[secondIndex], cards[thirdIndex])
                        if (GameLogic.canTradeCards(set)) {
                            add(set)
                        }
                    }
                }
            }
        }
        return tradeableSets.randomOrNull(random)
    }

}

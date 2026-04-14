package com.lithylabs.allies.game

import kotlin.random.*

sealed interface RandomAiStep {
    data class ApplyAction(
        val action: GameAction,
    ) : RandomAiStep

    data object EndTurn : RandomAiStep
}

object RandomAi {
    private const val MAX_ATTACKS_PER_TURN = 3

    fun playTurn(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random = Random.Default,
    ): GameState {
        val currentState = GameLogic.projectCurrentState(gameState)
        require(gameState.players.getValue(currentState.playerId).controller == PlayerController.RandomAi) {
            "Current player ${currentState.playerId} is not controlled by RandomAi."
        }

        val playerId = currentState.playerId
        var updatedState = gameState
        repeat(100) {
            if (GameLogic.projectCurrentState(updatedState).playerId != playerId) {
                return updatedState
            }
            updatedState = applyStep(updatedState, mapConfig, nextStep(updatedState, mapConfig, random), random)
        }
        return updatedState
    }

    fun nextStep(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random = Random.Default,
    ): RandomAiStep {
        val currentState = GameLogic.projectCurrentState(gameState)
        require(gameState.players.getValue(currentState.playerId).controller == PlayerController.RandomAi) {
            "Current player ${currentState.playerId} is not controlled by RandomAi."
        }

        return when (currentState.phase) {
            TurnPhase.Draft -> draftStep(gameState, currentState, random)
            TurnPhase.Attack -> attackStep(gameState, mapConfig, random)
            TurnPhase.Fortify -> RandomAiStep.EndTurn
        }
    }

    fun applyStep(
        gameState: GameState,
        mapConfig: MapConfig,
        step: RandomAiStep,
        random: Random = Random.Default,
    ): GameState = when (step) {
        is RandomAiStep.ApplyAction -> GameLogic.applyAction(
            gameState = gameState,
            mapConfig = mapConfig,
            action = step.action,
            random = random,
        )
        RandomAiStep.EndTurn -> GameLogic.endTurn(gameState, mapConfig = mapConfig, random = random)
    }

    private fun draftStep(
        gameState: GameState,
        currentState: CurrentState,
        random: Random,
    ): RandomAiStep {
        if (GameLogic.currentPlayerCards(gameState).size >= GameLogic.FORCED_CARD_TRADE_HAND_SIZE) {
            val tradeableSet = randomTradeableSet(GameLogic.currentPlayerCards(gameState), random)
                ?: error("Random AI must trade cards but has no valid set.")
            return RandomAiStep.ApplyAction(
                GameAction.TradeCards(
                    actionIndex = GameLogic.nextActionIndex(gameState),
                    cardIds = tradeableSet.map { it.id },
                ),
            )
        }

        if (currentState.resources > 0) {
            val ownedCountryIds = currentState.map
                .filterValues { it.ownerId == currentState.playerId }
                .keys
                .toList()
            if (ownedCountryIds.isNotEmpty()) {
                return RandomAiStep.ApplyAction(
                    GameAction.AdjustDraftTroops(
                        actionIndex = GameLogic.nextActionIndex(gameState),
                        country = ownedCountryIds.random(random),
                        numberTroops = 1,
                    ),
                )
            }
        }

        return RandomAiStep.ApplyAction(GameAction.EndDraft(GameLogic.nextActionIndex(gameState)))
    }

    private fun attackStep(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random,
    ): RandomAiStep {
        val currentTurn = gameState.turns.last()
        val attacksThisTurn = currentTurn.actions.count { it is GameAction.AttackCountry }
        val attack = if (attacksThisTurn < MAX_ATTACKS_PER_TURN) {
            randomAttack(gameState, mapConfig, random)
        } else {
            null
        }

        return if (attack == null) {
            RandomAiStep.ApplyAction(GameAction.EndAttack(GameLogic.nextActionIndex(gameState)))
        } else {
            RandomAiStep.ApplyAction(attack)
        }
    }

    private fun randomAttack(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random,
    ): GameAction.AttackCountry? {
        val currentState = GameLogic.projectCurrentState(gameState)
        val attacks = currentState.map
            .filterValues { it.ownerId == currentState.playerId && it.troopCount > 1 }
            .flatMap { (sourceCountryId, _) ->
                MapLogic.adjacentCountryIds(mapConfig, sourceCountryId)
                    .filter { targetCountryId -> currentState.map[targetCountryId]?.ownerId != currentState.playerId }
                    .map { targetCountryId -> sourceCountryId to targetCountryId }
            }
        val (sourceCountryId, targetCountryId) = attacks.randomOrNull(random) ?: return null
        return GameAction.AttackCountry(
            actionIndex = GameLogic.nextActionIndex(gameState),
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

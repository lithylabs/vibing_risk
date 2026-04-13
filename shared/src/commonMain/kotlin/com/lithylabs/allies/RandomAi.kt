package com.lithylabs.allies

import kotlin.random.*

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

        var updatedState = tradeRequiredCards(gameState, random)
        updatedState = draftAllTroops(updatedState, random)
        updatedState = GameLogic.endDraft(updatedState)
        updatedState = makeRandomAttacks(updatedState, mapConfig, random)
        updatedState = GameLogic.endAttack(updatedState)
        return GameLogic.endTurn(updatedState, mapConfig = mapConfig, random = random)
    }

    private fun tradeRequiredCards(
        gameState: GameState,
        random: Random,
    ): GameState {
        var updatedState = gameState
        while (GameLogic.currentPlayerCards(updatedState).size >= GameLogic.FORCED_CARD_TRADE_HAND_SIZE) {
            val tradeableSet = randomTradeableSet(GameLogic.currentPlayerCards(updatedState), random) ?: break
            updatedState = GameLogic.applyAction(
                gameState = updatedState,
                mapConfig = emptyMapConfig(),
                action = GameAction.TradeCards(
                    actionIndex = GameLogic.nextActionIndex(updatedState),
                    cardIds = tradeableSet.map { it.id },
                ),
                random = random,
            )
        }
        return updatedState
    }

    private fun draftAllTroops(
        gameState: GameState,
        random: Random,
    ): GameState {
        var updatedState = gameState
        while (true) {
            val currentState = GameLogic.projectCurrentState(updatedState)
            if (currentState.resources <= 0) {
                return updatedState
            }

            val ownedCountryIds = currentState.map
                .filterValues { it.ownerId == currentState.playerId }
                .keys
                .toList()
            if (ownedCountryIds.isEmpty()) {
                return updatedState
            }

            updatedState = GameLogic.applyAction(
                gameState = updatedState,
                mapConfig = emptyMapConfig(),
                action = GameAction.PlaceTroops(
                    actionIndex = GameLogic.nextActionIndex(updatedState),
                    country = ownedCountryIds.random(random),
                    numberTroops = 1,
                ),
                random = random,
            )
        }
    }

    private fun makeRandomAttacks(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random,
    ): GameState {
        var updatedState = gameState
        repeat(MAX_ATTACKS_PER_TURN) {
            val attack = randomAttack(updatedState, mapConfig, random) ?: return updatedState
            updatedState = GameLogic.applyAction(
                gameState = updatedState,
                mapConfig = mapConfig,
                action = attack,
                random = random,
            )
        }
        return updatedState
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

    private fun emptyMapConfig() = MapConfig(
        width = 0.0,
        height = 0.0,
        countries = emptyList(),
    )
}

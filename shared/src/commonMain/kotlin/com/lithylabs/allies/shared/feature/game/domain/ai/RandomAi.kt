package com.lithylabs.allies.shared.feature.game.domain.ai

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

object RandomAi {
    private const val MAX_ATTACKS_PER_TURN = 3

    fun create(playerId: String): Ai = RandomAiInstance(playerId)

    fun playTurn(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random = Random.Default,
        aiActionsThisTurn: List<GameAction> = emptyList(),
    ): GameState {
        val currentState = GameProjector.projectCurrentState(gameState)
        require(gameState.player(currentState.currentPlayerId).controller.isAi()) {
            "Current player ${currentState.currentPlayerId} is not controlled by an AI."
        }

        val playerId = currentState.currentPlayerId
        var updatedState = gameState
        var updatedActions = aiActionsThisTurn
        var previousAction: GameAction? = null
        repeat(100) {
            if (GameProjector.projectCurrentState(updatedState).currentPlayerId != playerId) {
                return updatedState
            }
            val applied = applyAction(
                gameState = updatedState,
                mapConfig = mapConfig,
                action = nextAction(updatedState, mapConfig, random, updatedActions),
                random = random,
                previousAction = previousAction,
            )
            updatedState = applied.gameState
            updatedActions = updatedActions + applied.action
            previousAction = applied.action
        }
        return updatedState
    }

    fun nextAction(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random,
        aiActionsThisTurn: List<GameAction>,
    ): GameAction {
        val currentState = GameProjector.projectCurrentState(gameState)
        require(gameState.player(currentState.currentPlayerId).controller.isAi()) {
            "Current player ${currentState.currentPlayerId} is not controlled by an AI."
        }

        return when (currentState.phase) {
            TurnPhase.Draft -> draftAction(gameState, currentState, random)
            TurnPhase.Attack -> attackAction(gameState, mapConfig, random, aiActionsThisTurn)
            TurnPhase.Fortify -> GameAction.EndTurn(
                actionIndex = gameState.nextActionIndex,
                playerId = currentState.currentPlayerId,
            )
        }
    }

    private class RandomAiInstance(
        private val playerId: String,
    ) : Ai {
        private val actionsThisTurn = mutableListOf<GameAction>()
        private lateinit var mapConfig: MapConfig
        private lateinit var random: Random
        private lateinit var gameState: GameState

        override fun seed(input: AiSeedInput) {
            require(input.playerId == playerId) {
                "RandomAi was created for $playerId but seeded for ${input.playerId}."
            }
            mapConfig = input.mapConfig
            random = input.random
            gameState = input.gameState
        }

        override fun firstAction(): GameAction =
            createAction(gameState)

        override fun nextAction(
            gameState: GameState,
            lastAction: GameAction,
        ): GameAction {
            this.gameState = gameState
            return createAction(gameState)
        }

        private fun createAction(gameState: GameState): GameAction =
            nextAction(
                gameState = gameState,
                mapConfig = mapConfig,
                random = random,
                aiActionsThisTurn = actionsThisTurn,
            ).also { action -> actionsThisTurn += action }
    }

    fun applyAction(
        gameState: GameState,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random = Random.Default,
        previousAction: GameAction? = null,
    ): AppliedGameAction =
        GameLogic.applyAction(
            gameState = gameState,
            mapConfig = mapConfig,
            action = action,
            random = random,
            previousAction = previousAction,
        )

    private fun draftAction(
        gameState: GameState,
        currentState: GameState,
        random: Random,
    ): GameAction {
        if (GameLogic.currentPlayerCards(gameState).size >= GameLogic.FORCED_CARD_TRADE_HAND_SIZE) {
            val tradeableSet = randomTradeableSet(GameLogic.currentPlayerCards(gameState), random)
                ?: error("Random AI must trade cards but has no valid set.")
            return GameAction.TradeCards(
                actionIndex = gameState.nextActionIndex,
                cardIds = tradeableSet.map { it.id },
                playerId = currentState.currentPlayerId,
            )
        }

        if (currentState.playerResources > 0) {
            val ownedCountryIds = currentState.map
                .filterValues { it.ownerId == currentState.currentPlayerId }
                .keys
                .toList()
            if (ownedCountryIds.isNotEmpty()) {
                return GameAction.AdjustDraftTroops(
                    actionIndex = gameState.nextActionIndex,
                    country = ownedCountryIds.random(random),
                    numberTroops = 1,
                    playerId = currentState.currentPlayerId,
                )
            }
        }

        return GameAction.EndDraft(
            actionIndex = gameState.nextActionIndex,
            playerId = currentState.currentPlayerId,
        )
    }

    private fun attackAction(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random,
        aiActionsThisTurn: List<GameAction>,
    ): GameAction {
        val attacksThisTurn = aiActionsThisTurn.count { it is GameAction.AttackCountry }
        val attack = if (attacksThisTurn < MAX_ATTACKS_PER_TURN) {
            randomAttack(gameState, mapConfig, random)
        } else {
            null
        }

        return if (attack == null) {
            GameAction.EndAttack(
                actionIndex = gameState.nextActionIndex,
                playerId = gameState.currentPlayerId,
            )
        } else {
            attack
        }
    }

    private fun randomAttack(
        gameState: GameState,
        mapConfig: MapConfig,
        random: Random,
    ): GameAction.AttackCountry? {
        val currentState = GameProjector.projectCurrentState(gameState)
        val attacks = currentState.map
            .filterValues { it.ownerId == currentState.currentPlayerId && it.troopCount > 1 }
            .flatMap { (sourceCountryId, _) ->
                MapLogic.adjacentCountryIds(mapConfig, sourceCountryId)
                    .filter { targetCountryId -> currentState.map[targetCountryId]?.ownerId != currentState.currentPlayerId }
                    .map { targetCountryId -> sourceCountryId to targetCountryId }
            }
        val (sourceCountryId, targetCountryId) = attacks.randomOrNull(random) ?: return null
        return GameAction.AttackCountry(
            actionIndex = gameState.nextActionIndex,
            attackerCountry = sourceCountryId,
            defenderCountry = targetCountryId,
            playerId = currentState.currentPlayerId,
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

package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

class JeffreyAiSession(
    override val memory: JeffreyMemory,
    var context: JeffreyAiContext,
) : AiSession {
    override val phase: TurnPhase
        get() = context.phase

    override fun restoreMemory(inputMemory: AiMemory) {
        super.restoreMemory(inputMemory)
        if (inputMemory is JeffreyMemory) {
            memory.enemyPlayerId = inputMemory.enemyPlayerId
        }
    }

    override fun seedActionHistory(actionHistory: List<GameAction>) {
        context.recentActions.clear()
        context.recentActions.addAll(actionHistory)
    }

    override fun syncTurnState(
        gameState: GameState,
        action: GameAction?,
    ) {
        super.syncTurnState(gameState, action)
        context.phase = gameState.phase
        context.nextActionIndex = gameState.nextActionIndex
        context.draftTroopsRemaining = gameState.playerResources
        context.tradeableCardIds.clear()
        GameLogic.firstTradeableSet(gameState.player(memory.playerId).cards)
            ?.mapTo(context.tradeableCardIds) { card -> card.id }
        context.cardResourceGain = if (context.tradeableCardIds.isNotEmpty()) {
            gameState.nextCardTradeBonus
        } else {
            0
        }
        context.countryStates.clear()
        context.countryStates.putAll(gameState.map)
        context.ownedCountriesByPlayer.clear()
        gameState.map.entries
            .groupBy(
                keySelector = { (_, country) -> country.ownerId },
                valueTransform = { (countryId, _) -> countryId },
            )
            .forEach { (playerId, countryIds) ->
                context.ownedCountriesByPlayer[playerId] = countryIds.toMutableList()
            }
        context.legalAttacks.replaceAllFrom(gameState)
        if (
            action is GameAction.AttackCountry &&
            action.playerId == memory.playerId
        ) {
            context.attackActionsThisTurn += 1
        }
    }

    override fun endPhaseAction(): GameAction =
        when (context.phase) {
            TurnPhase.Draft -> GameAction.EndDraft(context.nextActionIndex, memory.playerId)
            TurnPhase.Attack -> GameAction.EndAttack(context.nextActionIndex, memory.playerId)
            TurnPhase.Fortify -> GameAction.EndTurn(context.nextActionIndex, memory.playerId)
        }

    private fun MutableList<AiLegalAttack>.replaceAllFrom(gameState: GameState) {
        val updatedAttacks = mapNotNull { attack ->
            val attacker = gameState.map[attack.attackerCountry] ?: return@mapNotNull null
            val defender = gameState.map[attack.defenderCountry] ?: return@mapNotNull null
            if (
                attacker.ownerId == memory.playerId &&
                defender.ownerId != memory.playerId &&
                attacker.troopCount > 1
            ) {
                attack.copy(
                    attackerTroops = attacker.troopCount,
                    defenderTroops = defender.troopCount,
                    defenderPlayerId = defender.ownerId,
                )
            } else {
                null
            }
        }
        clear()
        addAll(updatedAttacks)
    }
}

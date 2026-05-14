package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Collects common turn facts used by Jeffrey's goals and plans.
 */
data object JeffreyBasicAnalyzer : AiAnalyzer<JeffreyAiSession> {
    override fun analyze(
        session: JeffreyAiSession,
        step: GameStep,
        mapConfig: MapConfig,
    ) {
        val gameState = step.gameState
        val mapHelper = MapHelper(
            gameState = gameState,
            mapConfig = mapConfig,
        )
        session.context.phase = gameState.phase
        session.context.nextActionIndex = gameState.nextActionIndex
        if (
            step.action is GameAction.AttackCountry &&
            step.action.playerId == session.memory.playerId
        ) {
            session.context.attackActionsThisTurn += 1
        }
        session.context.draftTroopsRemaining = gameState.playerResources
        session.context.cardResourceGain = cardResourceGain(
            gameState = gameState,
            playerId = session.memory.playerId,
        )
        session.context.tradeableCardIds.clear()
        GameLogic.firstTradeableSet(gameState.player(session.memory.playerId).cards)
            ?.mapTo(session.context.tradeableCardIds) { card -> card.id }
        session.context.ownedCountriesByPlayer.clear()
        mapHelper.ownedCountriesByPlayer().forEach { (playerId, countryIds) ->
            session.context.ownedCountriesByPlayer[playerId] = countryIds.toMutableList()
        }
    }

    /**
     * Estimates draft resources available after optional card trade.
     */
    private fun cardResourceGain(
        gameState: GameState,
        playerId: String,
    ): Int =
        if (GameLogic.firstTradeableSet(gameState.player(playerId).cards) != null) {
            gameState.nextCardTradeBonus
        } else {
            0
        }

}

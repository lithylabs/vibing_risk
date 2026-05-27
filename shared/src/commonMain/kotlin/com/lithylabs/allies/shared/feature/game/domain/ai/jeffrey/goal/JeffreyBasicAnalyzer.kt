package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Collects common turn facts used by Jeffrey's goals and objectives.
 */
data object JeffreyBasicAnalyzer : AiAnalyzer<JeffreyAiSession> {
    override fun analyze(
        session: JeffreyAiSession,
        gameState: GameState,
        action: GameAction?,
        mapConfig: MapConfig,
    ) {
        val mapHelper = MapHelper(
            gameState = gameState,
            mapConfig = mapConfig,
        )
        session.context.phase = gameState.phase
        session.context.nextActionIndex = gameState.nextActionIndex
        session.context.draftTroopsRemaining = gameState.playerResources
        session.context.playerConquered = gameState.playerConquered
        if (gameState.phase == TurnPhase.Draft && !gameState.playerConquered) {
            session.context.failedStrandedGetCardTargetKeys.clear()
        }
        session.context.cardResourceGain = cardResourceGain(
            gameState = gameState,
            playerId = session.memory.playerId,
        )
        session.context.countryStates.clear()
        session.context.countryStates.putAll(gameState.map)
        session.context.adjacentCountryIdsByCountry.clear()
        mapConfig.countries.forEach { country ->
            session.context.adjacentCountryIdsByCountry[country.id] = MapLogic.adjacentCountryIds(
                mapConfig = mapConfig,
                countryId = country.id,
            )
        }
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

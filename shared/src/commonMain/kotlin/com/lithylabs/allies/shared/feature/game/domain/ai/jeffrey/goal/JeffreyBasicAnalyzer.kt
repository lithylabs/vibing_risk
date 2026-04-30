package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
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
        session.context.phase = gameState.phase
        session.context.nextActionIndex = gameState.nextActionIndex
        session.context.draftTroopsRemaining = gameState.playerResources
        session.context.cardResourceGain = cardResourceGain(
            gameState = gameState,
            playerId = session.memory.playerId,
        )
        session.context.ownedCountriesByPlayer.clear()
        ownedCountriesByPlayer(gameState).forEach { (playerId, countryIds) ->
            session.context.ownedCountriesByPlayer[playerId] = countryIds.toMutableList()
        }
    }

    /**
     * Estimates draft resources available after optional card trade.
     */
    private fun cardResourceGain(
        gameState: GameState,
        playerId: Int,
    ): Int =
        if (GameLogic.firstTradeableSet(gameState.player(playerId).cards) != null) {
            gameState.nextCardTradeBonus
        } else {
            0
        }

    /**
     * Groups currently owned countries by player.
     */
    private fun ownedCountriesByPlayer(
        gameState: GameState,
    ): Map<Int, List<String>> =
        gameState.map
            .entries
            .groupBy(
                keySelector = { (_, country) -> country.ownerId },
                valueTransform = { (countryId, _) -> countryId },
            )
}

package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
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
        session.context.ownedCountries = ownedCountries(
            gameState = gameState,
            playerId = session.memory.playerId,
        )
    }

    /**
     * Identifies countries currently owned by [playerId].
     */
    private fun ownedCountries(
        gameState: GameState,
        playerId: Int,
    ): List<String> =
        gameState.map
            .filterValues { country -> country.ownerId == playerId }
            .keys
            .toList()
}

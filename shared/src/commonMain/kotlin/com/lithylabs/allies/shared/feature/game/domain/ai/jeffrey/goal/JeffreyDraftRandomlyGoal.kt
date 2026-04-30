package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Goal to place available draft troops without a more specific strategic target.
 */
data object JeffreyDraftRandomlyGoal : AiAnalyzer<JeffreyAiSession>, AiGoal<JeffreyAiSession> {
    override fun analyze(
        session: JeffreyAiSession,
        step: GameStep,
        mapConfig: MapConfig,
    ) {
        val gameState = step.gameState
        val existingContext = session.context
        session.context = JeffreyAiContext(
            phase = gameState.phase,
            nextActionIndex = gameState.nextActionIndex,
            draftTroopsRemaining = gameState.playerResources,
            ownedCountries = ownedCountries(
                gameState = gameState,
                playerId = session.memory.playerId,
            ),
            legalAttacks = existingContext.legalAttacks,
        )
    }

    override fun createPlan(session: JeffreyAiSession): AiPlan<JeffreyAiSession>? {
        val context = session.context
        return if (
            context.phase == TurnPhase.Draft &&
            context.draftTroopsRemaining > 0 &&
            context.ownedCountries.isNotEmpty()
        ) {
            JeffreyRandomDraftPlan(
                totalTroops = context.draftTroopsRemaining,
                candidateCountries = context.ownedCountries,
            )
        } else {
            null
        }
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

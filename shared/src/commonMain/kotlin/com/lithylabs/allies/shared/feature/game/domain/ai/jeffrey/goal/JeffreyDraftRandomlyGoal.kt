package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Goal to place available draft troops without a more specific strategic target.
 */
data object JeffreyDraftRandomlyGoal : AiGoal<JeffreyAiSession> {
    override fun createObjectives(session: JeffreyAiSession): List<AiObjective<JeffreyAiSession>> {
        val context = session.context
        val ownedCountries = context.ownedCountriesByPlayer[session.memory.playerId].orEmpty()
        val canDraft =
            context.phase == TurnPhase.Draft &&
                context.draftTroopsRemaining > 0 &&
                ownedCountries.isNotEmpty()
        return listOf(
            JeffreyRandomDraftObjective(
                totalTroops = context.draftTroopsRemaining,
                candidateCountries = ownedCountries,
                unavailableReason = if (canDraft) null else when {
                    context.phase != TurnPhase.Draft -> "not in draft phase"
                    context.draftTroopsRemaining <= 0 -> "no draft troops remaining"
                    ownedCountries.isEmpty() -> "no owned countries to draft on"
                    else -> "random draft unavailable"
                },
            )
        )
    }
}

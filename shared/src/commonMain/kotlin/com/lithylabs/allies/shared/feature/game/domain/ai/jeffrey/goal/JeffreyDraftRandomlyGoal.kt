package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Goal to place available draft troops without a more specific strategic target.
 */
data object JeffreyDraftRandomlyGoal : AiGoal<JeffreyAiSession> {
    override fun createObjective(session: JeffreyAiSession): AiObjective<JeffreyAiSession> {
        val context = session.context
        val ownedCountries = context.ownedCountriesByPlayer[session.memory.playerId].orEmpty()
        return if (
            context.phase == TurnPhase.Draft &&
            context.draftTroopsRemaining > 0 &&
            ownedCountries.isNotEmpty()
        ) {
            JeffreyRandomDraftObjective(
                totalTroops = context.draftTroopsRemaining,
                candidateCountries = ownedCountries,
            )
        } else {
            InactiveAiObjective(
                goal = this,
                commentName = "RandomDraft",
                reason = when {
                    context.phase != TurnPhase.Draft -> "not in draft phase"
                    context.draftTroopsRemaining <= 0 -> "no draft troops remaining"
                    ownedCountries.isEmpty() -> "no owned countries to draft on"
                    else -> "random draft unavailable"
                },
            )
        }
    }
}

package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Goal to place available draft troops without a more specific strategic target.
 */
data object JeffreyDraftRandomlyGoal : AiGoal<JeffreyAiSession> {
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
}

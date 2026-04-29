package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Goal to place available draft troops without a more specific strategic target.
 */
data object DraftRandomlyGoal : JeffreyGoal {
    override fun isApplicable(context: JeffreyContext): Boolean =
        context.phase == TurnPhase.Draft &&
            context.draftTroopsRemaining > 0 &&
            context.ownedCountries.isNotEmpty()

    override fun createPlan(context: JeffreyContext): JeffreyPlan =
        RandomDraftPlan(
            totalTroops = context.draftTroopsRemaining,
            candidateCountries = context.ownedCountries,
        )
}

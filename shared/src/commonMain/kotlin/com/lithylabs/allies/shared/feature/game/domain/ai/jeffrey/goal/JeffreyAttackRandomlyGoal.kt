package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Goal to attack randomly when no more specific attack plan is available.
 */
data object JeffreyAttackRandomlyGoal : AiGoal<JeffreyAiSession> {
    override fun createPlan(session: JeffreyAiSession): AiPlan<JeffreyAiSession>? {
        val context = session.context
        return if (
            context.phase == TurnPhase.Attack &&
            context.legalAttacks.isNotEmpty()
        ) {
            JeffreyRandomAttackPlan(candidateAttacks = context.legalAttacks.toList())
        } else {
            null
        }
    }
}

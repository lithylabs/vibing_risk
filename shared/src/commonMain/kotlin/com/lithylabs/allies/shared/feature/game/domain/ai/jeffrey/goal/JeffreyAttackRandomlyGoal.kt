package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*

/**
 * Goal to attack randomly when no more specific attack objective is available.
 */
data object JeffreyAttackRandomlyGoal : AiGoal<JeffreyAiSession> {
    override fun createObjective(session: JeffreyAiSession): AiObjective<JeffreyAiSession>? {
        val context = session.context
        return if (context.legalAttacks.isNotEmpty()) {
            JeffreyRandomAttackObjective(candidateAttacks = context.legalAttacks.toList())
        } else {
            null
        }
    }
}

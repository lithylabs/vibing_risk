package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Goal to attack randomly when no more specific attack objective is available.
 */
data object JeffreyAttackRandomlyGoal : AiGoal<JeffreyAiSession> {
    override fun createObjectives(session: JeffreyAiSession): List<AiObjective<JeffreyAiSession>> {
        val context = session.context
        val canAttack = context.phase == TurnPhase.Attack && context.legalAttacks.isNotEmpty()
        return listOf(
            JeffreyRandomAttackObjective(
                candidateAttacks = context.legalAttacks.toList(),
                unavailableReason = if (canAttack) null else if (context.phase == TurnPhase.Attack) {
                    "no legal attacks"
                } else {
                    "not in attack phase"
                },
            )
        )
    }
}

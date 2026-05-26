package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Goal to earn a card by capturing one cheap adjacent country.
 */
data object JeffreyGetCardGoal : AiGoal<JeffreyAiSession> {
    override fun createObjectives(session: JeffreyAiSession): List<AiObjective<JeffreyAiSession>> =
        listOf(
            JeffreyGetCardObjective(
                targets = JeffreyCheapCaptureTargets
                    .targets(session)
                    .filter { target -> target.isCandidateForCurrentPhase(session) },
                noTargetReason = noTargetReason(session),
            )
        )

    private fun noTargetReason(session: JeffreyAiSession): String =
        if (session.context.legalAttacks.none { attack -> attack.defenderTroops in JeffreyCheapCaptureTargets.CHEAP_DEFENDER_TROOPS }) {
            "no cheap 1-2 troop capture target"
        } else if (session.context.phase == TurnPhase.Draft) {
            "cheap capture targets require more draft troops than available"
        } else {
            "cheap capture targets are not ready to attack"
        }
}

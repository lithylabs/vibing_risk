package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*

/**
 * Creates current-turn goals from the session's memory and context.
 *
 * Goals describe what the AI wants to accomplish before that intent is converted
 * into an executable plan.
 */
class JeffreyGoalCreator(
    private val candidateGoals: List<JeffreyGoal> = listOf(DraftRandomlyGoal),
) {
    /**
     * Updates the session with goals for the current situation.
     */
    fun createGoals(session: JeffreyAiSession) {
        val context = session.context
            ?: error("JeffreySituationAnalyzer must run before creating goals.")
        session.goals = candidateGoals.filter { goal -> goal.isApplicable(context) }
    }
}

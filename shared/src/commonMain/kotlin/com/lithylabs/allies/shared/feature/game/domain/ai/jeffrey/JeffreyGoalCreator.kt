package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

/**
 * Creates current-turn goals from the session's memory and context.
 *
 * Goals describe what the AI wants to accomplish before that intent is converted
 * into an executable plan.
 */
class JeffreyGoalCreator {
    /**
     * Updates the session with goals for the current situation.
     */
    fun createGoals(session: JeffreyAiSession) {
        session.goals = emptyList()
    }
}

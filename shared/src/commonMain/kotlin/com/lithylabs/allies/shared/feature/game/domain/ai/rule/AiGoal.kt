package com.lithylabs.allies.shared.feature.game.domain.ai.rule

/**
 * Skill that may create a plan from analyzed session facts.
 */
interface AiGoal<Session: AiSession> : AiSkill<Session> {
    /**
     * Creates a plan for this goal, or returns null when this goal does not apply.
     */
    fun createPlan(session: Session): AiPlan<Session>?
}

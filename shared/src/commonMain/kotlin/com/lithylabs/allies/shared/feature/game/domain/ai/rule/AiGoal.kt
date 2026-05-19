package com.lithylabs.allies.shared.feature.game.domain.ai.rule

/**
 * Skill that creates concrete objectives from analyzed session facts.
 */
interface AiGoal<Session: AiSession> : AiSkill<Session> {
    /**
     * Creates one objective per objective type owned by this goal.
     */
    fun createObjectives(session: Session): List<AiObjective<Session>>
}

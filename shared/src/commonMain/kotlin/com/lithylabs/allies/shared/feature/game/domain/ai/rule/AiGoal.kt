package com.lithylabs.allies.shared.feature.game.domain.ai.rule

/**
 * Skill that creates concrete objectives from analyzed session facts.
 */
interface AiGoal<Session: AiSession> : AiSkill<Session> {
    /**
     * Creates one objective per objective type owned by this goal.
     */
    fun createObjectives(session: Session): List<AiObjective<Session>>

    /**
     * Creates replacement objectives after an existing objective asks to be replaced.
     */
    fun createReplacementObjectives(
        session: Session,
        objective: AiObjective<Session>,
    ): List<AiObjective<Session>> =
        createObjectives(session)
}

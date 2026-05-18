package com.lithylabs.allies.shared.feature.game.domain.ai.rule

/**
 * Skill that may create a concrete objective from analyzed session facts.
 */
interface AiGoal<Session: AiSession> : AiSkill<Session> {
    /**
     * Creates an objective for this goal, or returns null when this goal does not apply.
     */
    fun createObjective(session: Session): AiObjective<Session>?

    /**
     * Creates a replacement objective after an existing objective asks to be replaced.
     */
    fun createReplacementObjective(
        session: Session,
        objective: AiObjective<Session>,
    ): AiObjective<Session>? =
        createObjective(session)
}

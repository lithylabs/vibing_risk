package com.lithylabs.allies.shared.feature.game.domain.ai.rule

/**
 * Skill that creates a concrete objective from analyzed session facts.
 */
interface AiGoal<Session: AiSession> : AiSkill<Session> {
    /**
     * Creates an objective for this goal.
     *
     * Goals that cannot currently act should still return an objective with strength -1
     * and a reason that explains why it was skipped.
     */
    fun createObjective(session: Session): AiObjective<Session>

    /**
     * Creates a replacement objective after an existing objective asks to be replaced.
     */
    fun createReplacementObjective(
        session: Session,
        objective: AiObjective<Session>,
    ): AiObjective<Session> =
        createObjective(session)
}

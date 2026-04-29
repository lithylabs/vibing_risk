package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

/**
 * Converts current goals into an executable turn plan.
 *
 * Plans are the bridge between strategic goals and the action creator. A plan
 * should contain enough turn-local intent for the action creator to decide what
 * to do next and whether that intent is still feasible.
 */
class JeffreyPlanCreator {
    /**
     * Updates the session with a plan created from the current context and goals.
     *
     * Situation analysis must populate context before a plan can be created.
     */
    fun createPlan(session: JeffreyAiSession) {
        session.context ?: error("JeffreySituationAnalyzer must run before creating a plan.")
        session.plan = JeffreyPlan()
    }
}

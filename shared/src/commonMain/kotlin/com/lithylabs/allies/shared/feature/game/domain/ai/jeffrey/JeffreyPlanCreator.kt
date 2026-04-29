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
     * Updates the session with plans created from the current context and goals.
     *
     * Situation analysis must populate context before plans can be created.
     */
    fun createPlan(session: JeffreyAiSession) {
        val context = session.context ?: error("JeffreySituationAnalyzer must run before creating a plan.")
        val plans = session.goals.map { goal -> goal.createPlan(context) }
        // TODO: Sort plans by strategic priority once goals provide ranking signals.
        session.plans = plans
    }
}

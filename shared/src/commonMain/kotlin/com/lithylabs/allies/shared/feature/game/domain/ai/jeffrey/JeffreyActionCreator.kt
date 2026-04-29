package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Creates concrete game actions from the current plan and context.
 *
 * This is the boundary between AI intent and game-engine commands. It decides
 * whether the current plan can still be acted on and produces one legal action
 * for the game engine to apply.
 */
class JeffreyActionCreator(
    private val random: Random = Random.Default,
) {
    /**
     * Returns whether the current plan can still produce a valid action from the
     * current context.
     */
    fun isPlanFeasible(session: JeffreyAiSession): Boolean =
        session.context?.let { context -> session.plans.any { plan -> plan.isFeasible(context) } } == true

    /**
     * Creates the next concrete game action from the current plan and context.
     */
    fun createAction(session: JeffreyAiSession): GameAction {
        val context = session.context
            ?: error("JeffreySituationAnalyzer must run before creating an action.")
        val plan = session.plans.firstOrNull { plan -> plan.isFeasible(context) }
        return if (plan != null) {
            plan.createAction(context, random)
        } else {
            endPhase(context)
        }
    }

    /**
     * Creates the phase-ending action used when no current plan can act.
     */
    private fun endPhase(context: JeffreyContext): GameAction =
        when (context.phase) {
            TurnPhase.Draft -> GameAction.EndDraft(context.nextActionIndex)
            TurnPhase.Attack -> GameAction.EndAttack(context.nextActionIndex)
            TurnPhase.Fortify -> GameAction.EndTurn(context.nextActionIndex)
        }
}

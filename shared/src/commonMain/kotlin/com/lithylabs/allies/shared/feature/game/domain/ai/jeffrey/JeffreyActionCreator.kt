package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Creates concrete game actions from the current plan and context.
 *
 * This is the boundary between AI intent and game-engine commands. It decides
 * whether the current plan can still be acted on and produces one legal action
 * for the game engine to apply.
 */
class JeffreyActionCreator {
    /**
     * Returns whether the current plan can still produce a valid action from the
     * current context.
     */
    fun isPlanFeasible(session: JeffreyAiSession): Boolean =
        session.plan != null

    /**
     * Creates the next concrete game action from the current plan and context.
     */
    fun createAction(session: JeffreyAiSession): GameAction {
        val context = session.context
            ?: error("JeffreySituationAnalyzer must run before creating an action.")
        return when (context.phase) {
            TurnPhase.Draft -> GameAction.EndDraft(context.nextActionIndex)
            TurnPhase.Attack -> GameAction.EndAttack(context.nextActionIndex)
            TurnPhase.Fortify -> GameAction.EndTurn(context.nextActionIndex)
        }
    }
}

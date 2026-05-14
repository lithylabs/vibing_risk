package com.lithylabs.allies.shared.feature.game.domain.ai.rule

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Turn-local intent that can produce concrete game actions.
 */
interface AiPlan<Session : AiSession> {
    /**
     * Higher strength plans are considered before lower strength plans.
     */
    val strength: Int
        get() = 0

    /**
     * Returns whether this plan can still act from the current session.
     */
    fun isFeasible(session: Session): Boolean

    /**
     * Creates the next game action for this plan.
     */
    fun createAction(
        session: Session,
        random: Random,
    ): GameAction
}

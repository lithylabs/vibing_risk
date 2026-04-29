package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Current-turn plan created from the latest memory, context, and goals.
 *
 * This is not persisted across turns. If the board changes enough that this plan
 * is no longer feasible, JeffreyStyleAi should create a new plan from the current
 * situation.
 */
interface JeffreyPlan {
    /**
     * Returns whether this plan can still act in the current context.
     */
    fun isFeasible(context: JeffreyContext): Boolean

    /**
     * Creates the next game action for this plan.
     */
    fun createAction(
        context: JeffreyContext,
        random: Random,
    ): GameAction
}

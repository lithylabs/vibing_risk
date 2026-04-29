package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan.*

/**
 * Strategic intent for the current turn.
 *
 * Goals are created from memory and context. They describe what the AI wants before
 * that intent is translated into concrete game actions.
 */
sealed interface JeffreyGoal {
    /**
     * Returns whether this goal applies to the current situation.
     */
    fun isApplicable(context: JeffreyContext): Boolean

    /**
     * Creates the plan that should pursue this goal.
     */
    fun createPlan(context: JeffreyContext): JeffreyPlan
}

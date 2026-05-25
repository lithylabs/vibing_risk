package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Shared policy values for objectives that execute an [AttackForest].
 */
object AttackForestConfig {
    /**
     * Safety multiplier used when estimating troops required to execute an attack forest.
     */
    const val ATTACK_COST_SAFETY_MULTIPLIER: Double = 1.25

    /**
     * Extra troops to keep on a completed branch after applying the safety multiplier.
     */
    const val BRANCH_TROOP_BUFFER: Int = 3
}

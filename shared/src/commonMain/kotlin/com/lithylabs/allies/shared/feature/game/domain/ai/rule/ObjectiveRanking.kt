package com.lithylabs.allies.shared.feature.game.domain.ai.rule

import kotlin.reflect.*

/**
 * Central ranking table for objective classes.
 *
 * Missing objective classes are errors so new AI behavior is explicitly ranked.
 */
class ObjectiveRanking(
    private val prioritiesByClass: Map<KClass<out AiObjective<*>>, Int>,
) {
    fun priority(clazz: KClass<out AiObjective<*>>): Int =
        prioritiesByClass[clazz]
            ?: error("No objective ranking for ${clazz.simpleName ?: clazz.toString()}")
}

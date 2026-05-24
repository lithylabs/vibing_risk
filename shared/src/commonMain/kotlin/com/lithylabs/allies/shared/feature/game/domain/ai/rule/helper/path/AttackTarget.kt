package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Attack tree node. Roots have [attackCountryId] set to null; captured nodes record who attacks them.
 *
 * @property countryId Country represented by this node.
 * @property attackCountryId Country that attacks this node, or null for roots.
 * @property ownerId Owner before this planned attack is executed.
 * @property troops Troops before this planned attack is executed.
 * @property cost Capture cost for this node.
 * @property targets Countries this node should attack after it is captured or used as a root.
 */
data class AttackTarget(
    val countryId: String,
    val attackCountryId: String?,
    val ownerId: String,
    val troops: Int,
    val cost: Int,
    val targets: List<AttackTarget> = emptyList(),
) {
    /**
     * Planned targets below this node in depth-first attack order.
     */
    fun executionTargets(): List<AttackTarget> =
        targets.flatMap { target ->
            listOf(target) + target.executionTargets()
        }
}

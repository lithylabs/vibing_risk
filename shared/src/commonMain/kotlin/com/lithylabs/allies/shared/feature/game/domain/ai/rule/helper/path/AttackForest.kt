package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Readable attack forest where each root owns the targets it should attack.
 *
 * @property roots Starting countries and their planned attack trees.
 * @property unreachableCountryIds Requested target country ids that could not be connected.
 */
data class AttackForest(
    val roots: List<AttackTarget>,
    val unreachableCountryIds: Set<String> = emptySet(),
) {
    /**
     * Planned targets in depth-first attack order.
     */
    fun executionTargets(): List<AttackTarget> =
        roots.flatMap(AttackTarget::executionTargets)

    /**
     * Planned targets in depth-first order, with smaller sibling branches before larger ones.
     */
    fun branchCostExecutionTargets(): List<AttackTarget> =
        roots.flatMap(AttackTarget::branchCostExecutionTargets)
}

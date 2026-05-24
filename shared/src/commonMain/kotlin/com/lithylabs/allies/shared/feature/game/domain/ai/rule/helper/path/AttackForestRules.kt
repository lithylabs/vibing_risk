package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Scoring knobs used while growing an attack forest.
 *
 * @property pathRules Rules passed to the underlying path finder.
 * @property branchPenalty Added score cost when a path branches from an already-used node.
 * @property rootSwitchPenalty Added score cost when starting an unused root.
 */
data class AttackForestRules(
    val pathRules: AttackPathRules = AttackPathRules(),
    val branchPenalty: Int = 2,
    val rootSwitchPenalty: Int = 3,
)

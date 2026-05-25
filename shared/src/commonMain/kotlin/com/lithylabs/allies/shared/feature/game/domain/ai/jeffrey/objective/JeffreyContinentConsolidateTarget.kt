package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

/**
 * Committed one-step attack that connects an outside owned stack to a continent network.
 *
 * @property attackerCountry Owned country outside the continent network that will draft and attack.
 * @property defenderCountry Enemy connector country to capture.
 * @property networkCountry Owned continent-network country adjacent to [defenderCountry].
 * @property attackerTroops Troops on [attackerCountry] when the target was selected.
 * @property defenderTroops Troops on [defenderCountry] when the target was selected.
 */
data class JeffreyContinentConsolidateTarget(
    val attackerCountry: String,
    val defenderCountry: String,
    val networkCountry: String,
    val attackerTroops: Int,
    val defenderTroops: Int,
)

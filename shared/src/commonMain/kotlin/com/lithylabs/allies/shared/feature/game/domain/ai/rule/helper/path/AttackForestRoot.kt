package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Candidate starting country for building an attack forest.
 *
 * @property countryId Root country id.
 * @property availableTroops Troop budget available to attacks from this root.
 * @property draftedTroops Draft troops assigned to make this root viable.
 */
data class AttackForestRoot(
    val countryId: String,
    val availableTroops: Int,
    val draftedTroops: Int = 0,
)

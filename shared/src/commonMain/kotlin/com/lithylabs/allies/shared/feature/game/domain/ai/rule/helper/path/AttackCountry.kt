package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Country facts needed by path planning.
 *
 * @property countryId Stable country id.
 * @property ownerId Current owner before any hypothetical path is executed.
 * @property troopCount Current troop count before any hypothetical path is executed.
 */
data class AttackCountry(
    val countryId: String,
    val ownerId: String,
    val troopCount: Int,
)

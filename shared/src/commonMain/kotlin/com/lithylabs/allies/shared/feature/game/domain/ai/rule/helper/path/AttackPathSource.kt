package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Source node that can start a candidate path.
 *
 * @property countryId Country where path search starts.
 * @property rootCountryId Original root whose troop budget pays for the path.
 * @property availableTroops Troop budget available from the root.
 * @property currentCostFromRoot Cost already spent from the root to reach this source.
 * @property draftedTroops Draft troops included in [availableTroops].
 */
data class AttackPathSource(
    val countryId: String,
    val rootCountryId: String = countryId,
    val availableTroops: Int,
    val currentCostFromRoot: Int = 0,
    val draftedTroops: Int = 0,
)

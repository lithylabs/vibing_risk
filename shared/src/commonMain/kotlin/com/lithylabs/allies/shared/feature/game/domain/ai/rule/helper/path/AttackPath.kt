package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Linear attack path from one source to one destination.
 *
 * @property sourceCountryId Country where this path starts.
 * @property rootCountryId Original root whose troop budget pays for this path.
 * @property availableTroops Troop budget available from the root.
 * @property currentCostFromRoot Cost already spent from the root before this path starts.
 * @property draftedTroops Draft troops included in the root budget.
 * @property captureCost Raw capture cost for this path only, excluding [currentCostFromRoot].
 * @property draftedTroopsUsed Draft troops consumed by this path segment.
 * @property cost Weighted path cost after draft troop multiplier is applied.
 * @property targets Ordered countries captured by this path.
 */
data class AttackPath(
    val sourceCountryId: String,
    val rootCountryId: String,
    val availableTroops: Int,
    val currentCostFromRoot: Int,
    val draftedTroops: Int,
    val captureCost: Int,
    val draftedTroopsUsed: Int,
    val cost: Int,
    val targets: List<AttackTarget>,
) {
    /**
     * Final captured country in this path.
     */
    val targetCountryId: String?
        get() = targets.lastOrNull()?.countryId

    /**
     * Ordered country ids captured by this path.
     */
    val capturedCountryIds: List<String>
        get() = targets.map(AttackTarget::countryId)
}

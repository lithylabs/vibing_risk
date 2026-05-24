package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Rules that constrain and score path search.
 *
 * @property blockedOwnerIds Owners that cannot be entered by generated paths.
 * @property blockedCountryIds Country ids that cannot be entered by generated paths.
 * @property maxDepth Optional maximum number of captures in a path.
 * @property draftedTroopMultiplier Cost multiplier for path cost paid by drafted troops.
 * @property costToCapture Cost function for entering a country.
 */
data class AttackPathRules(
    val blockedOwnerIds: Set<String> = emptySet(),
    val blockedCountryIds: Set<String> = emptySet(),
    val maxDepth: Int? = null,
    val draftedTroopMultiplier: Int = 2,
    val costToCapture: (AttackCountry) -> Int = { country -> country.troopCount + CAPTURE_COST },
) {
    private companion object {
        const val CAPTURE_COST = 1
    }
}

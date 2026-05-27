package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Query helper for board ownership, distance, and troop facts.
 */
class MapHelper(
    private val gameState: GameState,
    private val mapConfig: MapConfig,
) {
    /**
     * Groups currently owned countries by player.
     */
    fun ownedCountriesByPlayer(): Map<String, List<String>> =
        gameState.map
            .entries
            .groupBy(
                keySelector = { (_, country) -> country.ownerId },
                valueTransform = { (countryId, _) -> countryId },
            )

    /**
     * Returns country ids within [distance] steps of [countryIds], excluding [countryIds].
     */
    fun countryIdsWithinDistance(
        countryIds: Set<String>,
        distance: Int,
    ): Set<String> {
        require(distance >= 0) { "Distance cannot be negative." }

        val visited = countryIds.toMutableSet()
        var frontier = countryIds
        val results = mutableSetOf<String>()

        repeat(distance) {
            frontier = frontier
                .flatMap { countryId -> MapLogic.adjacentCountryIds(mapConfig, countryId) }
                .filterNot { countryId -> countryId in visited }
                .toSet()
            results.addAll(frontier)
            visited.addAll(frontier)
        }

        return results
    }

    /**
     * Counts troops owned by [playerId] in [countryIds].
     */
    fun troopCountOwnedByPlayer(
        countryIds: Iterable<String>,
        playerId: String,
    ): Int =
        countryIds.sumOf { countryId ->
            val country = gameState.map[countryId] ?: return@sumOf 0
            if (country.ownerId == playerId) country.troopCount else 0
        }

    /**
     * Returns whether every country in [countryIds] is owned by [playerId].
     */
    fun areAllOwnedBy(
        countryIds: Iterable<String>,
        playerId: String,
    ): Boolean =
        countryIds.any() &&
            countryIds.all { countryId -> gameState.map[countryId]?.ownerId == playerId }
}

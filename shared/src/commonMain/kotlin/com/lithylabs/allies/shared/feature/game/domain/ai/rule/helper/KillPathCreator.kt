package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Creates low-cost attack paths from candidate starting countries.
 */
class KillPathCreator {
    /**
     * Grows paths from each starting country until each completion group is reached or paths dead-end.
     */
    fun createPaths(
        startingCountries: List<String>,
        countriesForCompletion: Map<String, Set<String>>,
        countries: Map<String, CountryState>,
        mapConfig: MapConfig,
        blockedOwnerId: String,
    ): Map<String, List<JeffreyKillPath>> =
        startingCountries.associateWith { startCountryId ->
            createPathsForStartCountry(
                startCountryId = startCountryId,
                countriesForCompletion = countriesForCompletion,
                countries = countries,
                mapConfig = mapConfig,
                blockedOwnerId = blockedOwnerId,
            )
        }

    /**
     * Grows paths from one starting country until each completion group is reached or paths dead-end.
     */
    private fun createPathsForStartCountry(
        startCountryId: String,
        countriesForCompletion: Map<String, Set<String>>,
        countries: Map<String, CountryState>,
        mapConfig: MapConfig,
        blockedOwnerId: String,
    ): List<JeffreyKillPath> {
        val openPaths = initialPaths(
            startCountryId = startCountryId,
            countries = countries,
            mapConfig = mapConfig,
            blockedOwnerId = blockedOwnerId,
        ).toMutableList()
        val createdPaths = openPaths.toMutableList()
        val completedIds = mutableSetOf<String>()
        val bestCostByState = openPaths.associate { path -> path.stateKey() to path.totalCost }
            .toMutableMap()

        while (openPaths.isNotEmpty() && completedIds.size < countriesForCompletion.size) {
            val path = openPaths.removeCheapest()
            val newCompletedId = path.firstNewCompletionId(
                countriesForCompletion = countriesForCompletion,
                completedIds = completedIds,
            )
            if (newCompletedId != null) {
                path.markKilledPlayer(newCompletedId)
                completedIds.add(newCompletedId)
                if (completedIds.size == countriesForCompletion.size) {
                    break
                }
            }

            expandedPaths(
                path = path,
                countries = countries,
                mapConfig = mapConfig,
                blockedOwnerId = blockedOwnerId,
            ).forEach { expandedPath ->
                val stateKey = expandedPath.stateKey()
                val previousBestCost = bestCostByState[stateKey]
                if (previousBestCost == null || expandedPath.totalCost < previousBestCost) {
                    bestCostByState[stateKey] = expandedPath.totalCost
                    openPaths.add(expandedPath)
                    createdPaths.add(expandedPath)
                }
            }
        }

        return createdPaths
    }

    /**
     * Creates one-step paths from [startCountryId] into countries not owned by [blockedOwnerId].
     */
    private fun initialPaths(
        startCountryId: String,
        countries: Map<String, CountryState>,
        mapConfig: MapConfig,
        blockedOwnerId: String,
    ): List<JeffreyKillPath> =
        MapLogic.adjacentCountryIds(mapConfig, startCountryId)
            .mapNotNull { attackedCountryId ->
                val attackedCountry = countries[attackedCountryId] ?: return@mapNotNull null
                if (attackedCountry.ownerId == blockedOwnerId) {
                    return@mapNotNull null
                }

                JeffreyKillPath(
                    startCountryId = startCountryId,
                    previousPath = null,
                    attackedCountry = attackedCountry.toAttackedCountry(
                        countryId = attackedCountryId,
                        aggregateCost = attackedCountry.attackCost,
                    ),
                )
            }

    /**
     * Adds every unvisited adjacent country not owned by [blockedOwnerId].
     */
    private fun expandedPaths(
        path: JeffreyKillPath,
        countries: Map<String, CountryState>,
        mapConfig: MapConfig,
        blockedOwnerId: String,
    ): List<JeffreyKillPath> =
        MapLogic.adjacentCountryIds(mapConfig, path.currentCountryId)
            .mapNotNull { nextCountryId ->
                val nextCountry = countries[nextCountryId] ?: return@mapNotNull null
                if (nextCountry.ownerId == blockedOwnerId || path.hasAttacked(nextCountryId)) {
                    return@mapNotNull null
                }

                val aggregateCost = path.totalCost + nextCountry.attackCost
                JeffreyKillPath(
                    startCountryId = path.startCountryId,
                    previousPath = path,
                    attackedCountry = nextCountry.toAttackedCountry(
                        countryId = nextCountryId,
                        aggregateCost = aggregateCost,
                    ),
                )
            }

    private fun MutableList<JeffreyKillPath>.removeCheapest(): JeffreyKillPath {
        val cheapestIndex = indices.minBy { index -> this[index].totalCost }
        return removeAt(cheapestIndex)
    }

    private fun JeffreyKillPath.firstNewCompletionId(
        countriesForCompletion: Map<String, Set<String>>,
        completedIds: Set<String>,
    ): String? =
        countriesForCompletion
            .filterKeys { completionId -> completionId !in completedIds }
            .entries
            .firstOrNull { (_, countryIds) -> completes(countryIds) }
            ?.key

    private fun JeffreyKillPath.completes(countryIds: Set<String>): Boolean =
        countryIds.all { countryId -> hasAttacked(countryId) }

    private fun JeffreyKillPath.stateKey(): String =
        "$startCountryId|$currentCountryId|$attackedCountryIdsKey"

    private fun CountryState.toAttackedCountry(
        countryId: String,
        aggregateCost: Int,
    ): AttackedCountry =
        AttackedCountry(
            countryId = countryId,
            cost = attackCost,
            aggregateCost = aggregateCost,
        )

    private val CountryState.attackCost: Int
        get() = troopCount + CAPTURE_COST

    private companion object {
        const val CAPTURE_COST = 1
    }
}

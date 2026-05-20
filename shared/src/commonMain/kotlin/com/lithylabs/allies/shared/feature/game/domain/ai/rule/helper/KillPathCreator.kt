package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Creates the cheapest single attack path from each candidate starting country.
 */
class KillPathCreator {
    /**
     * Finds one completed kill path for each starting country that can stay within its cost budget.
     */
    fun createPaths(
        startingCountryMaxCosts: Map<String, Int>,
        targetPlayerId: String,
        targetCountryIds: Set<String>,
        countries: Map<String, CountryState>,
        mapConfig: MapConfig,
        blockedOwnerId: String,
    ): Map<String, List<JeffreyKillPath>> =
        startingCountryMaxCosts.mapNotNull { (startCountryId, maxCost) ->
            val killPath = createPathForStartCountry(
                startCountryId = startCountryId,
                targetPlayerId = targetPlayerId,
                targetCountryIds = targetCountryIds,
                countries = countries,
                mapConfig = mapConfig,
                blockedOwnerId = blockedOwnerId,
                maxCost = maxCost,
            )
            killPath?.let { path -> startCountryId to listOf(path) }
        }.toMap()

    /**
     * Grows paths from one starting country until the cheapest completed kill path is found.
     */
    private fun createPathForStartCountry(
        startCountryId: String,
        targetPlayerId: String,
        targetCountryIds: Set<String>,
        countries: Map<String, CountryState>,
        mapConfig: MapConfig,
        blockedOwnerId: String,
        maxCost: Int,
    ): JeffreyKillPath? {
        val openPaths = initialPaths(
            startCountryId = startCountryId,
            countries = countries,
            mapConfig = mapConfig,
            blockedOwnerId = blockedOwnerId,
            maxCost = maxCost,
        ).toMutableList()
        val bestCostByState = openPaths.associate { path -> path.stateKey() to path.totalCost }
            .toMutableMap()

        while (openPaths.isNotEmpty()) {
            val path = openPaths.removeCheapest()
            if (path.completes(targetCountryIds)) {
                path.markKilledPlayer(targetPlayerId)
                return path
            }

            val expandedPaths = expandedPaths(
                path = path,
                countries = countries,
                mapConfig = mapConfig,
                blockedOwnerId = blockedOwnerId,
                maxCost = maxCost,
            )
            expandedPaths.forEach { expandedPath ->
                val stateKey = expandedPath.stateKey()
                val previousBestCost = bestCostByState[stateKey]
                if (previousBestCost == null || expandedPath.totalCost < previousBestCost) {
                    bestCostByState[stateKey] = expandedPath.totalCost
                    openPaths.add(expandedPath)
                }
            }
        }

        return null
    }

    /**
     * Creates one-step paths from [startCountryId] into countries not owned by [blockedOwnerId].
     */
    private fun initialPaths(
        startCountryId: String,
        countries: Map<String, CountryState>,
        mapConfig: MapConfig,
        blockedOwnerId: String,
        maxCost: Int,
    ): List<JeffreyKillPath> =
        MapLogic.adjacentCountryIds(mapConfig, startCountryId)
            .mapNotNull { attackedCountryId ->
                val attackedCountry = countries[attackedCountryId] ?: return@mapNotNull null
                if (attackedCountry.ownerId == blockedOwnerId) {
                    return@mapNotNull null
                }
                val aggregateCost = attackedCountry.attackCost
                if (aggregateCost > maxCost) {
                    return@mapNotNull null
                }

                JeffreyKillPath(
                    startCountryId = startCountryId,
                    previousPath = null,
                    attackedCountry = attackedCountry(
                        countryId = attackedCountryId,
                        aggregateCost = aggregateCost,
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
        maxCost: Int,
    ): List<JeffreyKillPath> =
        MapLogic.adjacentCountryIds(mapConfig, path.currentCountryId)
            .mapNotNull { nextCountryId ->
                val nextCountry = countries[nextCountryId] ?: return@mapNotNull null
                if (nextCountry.ownerId == blockedOwnerId || path.hasAttacked(nextCountryId)) {
                    return@mapNotNull null
                }

                val aggregateCost = path.totalCost + nextCountry.attackCost
                if (aggregateCost > maxCost) {
                    return@mapNotNull null
                }
                JeffreyKillPath(
                    startCountryId = path.startCountryId,
                    previousPath = path,
                    attackedCountry = attackedCountry(
                        countryId = nextCountryId,
                        aggregateCost = aggregateCost,
                    ),
                )
            }

    private fun MutableList<JeffreyKillPath>.removeCheapest(): JeffreyKillPath {
        val cheapestIndex = indices.minBy { index -> this[index].totalCost }
        return removeAt(cheapestIndex)
    }

    private fun JeffreyKillPath.completes(countryIds: Set<String>): Boolean =
        countryIds.all { countryId -> hasAttacked(countryId) }

    private fun JeffreyKillPath.stateKey(): String =
        "$startCountryId|$currentCountryId|$attackedCountryIdsKey"

    private fun attackedCountry(
        countryId: String,
        aggregateCost: Int,
    ): AttackedCountry =
        AttackedCountry(
            countryId = countryId,
            aggregateCost = aggregateCost,
        )

    private val CountryState.attackCost: Int
        get() = troopCount + CAPTURE_COST

    private companion object {
        const val CAPTURE_COST = 1
    }
}

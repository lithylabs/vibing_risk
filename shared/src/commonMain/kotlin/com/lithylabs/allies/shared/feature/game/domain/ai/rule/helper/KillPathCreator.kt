package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Creates a practical greedy connection forest from owned start countries to all target countries.
 *
 * This intentionally avoids optimal path enumeration. Each step connects the nearest unconnected
 * target to the existing forest, then makes every country on that path a zero-cost source for the
 * next connection.
 */
class KillPathCreator {
    fun createPaths(
        startingCountryMaxCosts: Map<String, Int>,
        targetPlayerId: String,
        targetCountryIds: Set<String>,
        countries: Map<String, CountryState>,
        mapConfig: MapConfig,
        blockedOwnerId: String,
    ): Map<String, List<JeffreyKillPath>> {
        if (startingCountryMaxCosts.isEmpty() || targetCountryIds.isEmpty()) {
            return emptyMap()
        }

        val forest = GreedyForest(
            rootMaxCosts = startingCountryMaxCosts,
            targetCountryIds = targetCountryIds,
        )
        while (forest.remainingTargets.isNotEmpty()) {
            val connection = cheapestConnection(
                forest = forest,
                countries = countries,
                mapConfig = mapConfig,
                blockedOwnerId = blockedOwnerId,
            ) ?: return emptyMap()
            forest.add(connection)
        }

        return forest.toKillPaths(targetPlayerId)
    }

    private fun cheapestConnection(
        forest: GreedyForest,
        countries: Map<String, CountryState>,
        mapConfig: MapConfig,
        blockedOwnerId: String,
    ): Connection? {
        val openNodes = forest.sourceNodes().toMutableList()
        val bestAddedCostByState = openNodes.associate { node -> node.stateKey to 0 }.toMutableMap()
        while (openNodes.isNotEmpty()) {
            val node = openNodes.removeCheapest()
            if (node.countryId in forest.remainingTargets && node.path.isNotEmpty()) {
                return Connection(
                    rootCountryId = node.rootCountryId,
                    path = node.path,
                    costByCountryId = node.costByCountryId,
                )
            }

            MapLogic.adjacentCountryIds(mapConfig, node.countryId).forEach { nextCountryId ->
                val nextCountry = countries[nextCountryId] ?: return@forEach
                val nextTreeRoot = forest.rootFor(nextCountryId)
                if (nextTreeRoot != null && nextTreeRoot != node.rootCountryId) {
                    return@forEach
                }
                if (nextCountry.ownerId == blockedOwnerId && nextCountryId !in forest.treeCountries) {
                    return@forEach
                }
                val additionalCost = if (nextCountryId in forest.treeCountries) {
                    0
                } else {
                    nextCountry.attackCost
                }
                val nextAddedCost = node.addedCost + additionalCost
                if (forest.totalCost(node.rootCountryId) + nextAddedCost > forest.maxCost(node.rootCountryId)) {
                    return@forEach
                }
                val nextNode = SearchNode(
                    countryId = nextCountryId,
                    rootCountryId = node.rootCountryId,
                    addedCost = nextAddedCost,
                    path = if (nextCountryId in forest.treeCountries) {
                        node.path
                    } else {
                        node.path + nextCountryId
                    },
                    costByCountryId = if (nextCountryId in forest.treeCountries) {
                        node.costByCountryId
                    } else {
                        node.costByCountryId + (nextCountryId to additionalCost)
                    },
                )
                val previousBestCost = bestAddedCostByState[nextNode.stateKey]
                if (previousBestCost == null || nextAddedCost < previousBestCost) {
                    bestAddedCostByState[nextNode.stateKey] = nextAddedCost
                    openNodes += nextNode
                }
            }
        }
        return null
    }

    private class GreedyForest(
        private val rootMaxCosts: Map<String, Int>,
        private val targetCountryIds: Set<String>,
    ) {
        private val treeRootByCountry: MutableMap<String, String> =
            rootMaxCosts.keys.associateWith { rootCountryId -> rootCountryId }.toMutableMap()
        private val capturedCountriesByRoot: MutableMap<String, MutableList<AttackedCountry>> =
            rootMaxCosts.keys.associateWith { mutableListOf<AttackedCountry>() }.toMutableMap()
        private val totalCostByRoot: MutableMap<String, Int> =
            rootMaxCosts.keys.associateWith { 0 }.toMutableMap()

        val treeCountries: Set<String>
            get() = treeRootByCountry.keys

        val remainingTargets: MutableSet<String> = targetCountryIds.toMutableSet()

        fun sourceNodes(): List<SearchNode> =
            treeRootByCountry.map { (countryId, rootCountryId) ->
                SearchNode(
                    countryId = countryId,
                    rootCountryId = rootCountryId,
                    addedCost = 0,
                    path = emptyList(),
                )
            }

        fun totalCost(rootCountryId: String): Int =
            totalCostByRoot.getValue(rootCountryId)

        fun maxCost(rootCountryId: String): Int =
            rootMaxCosts.getValue(rootCountryId)

        fun rootFor(countryId: String): String? =
            treeRootByCountry[countryId]

        fun add(connection: Connection) {
            val capturedCountries = capturedCountriesByRoot.getValue(connection.rootCountryId)
            var aggregateCost = totalCostByRoot.getValue(connection.rootCountryId)
            connection.path.forEach { countryId ->
                if (countryId !in treeRootByCountry) {
                    treeRootByCountry[countryId] = connection.rootCountryId
                    aggregateCost += connection.costByCountryId.getValue(countryId)
                    capturedCountries += AttackedCountry(
                        countryId = countryId,
                        aggregateCost = aggregateCost,
                    )
                }
            }
            totalCostByRoot[connection.rootCountryId] = aggregateCost
            remainingTargets.removeAll(connection.path.toSet())
        }

        fun toKillPaths(targetPlayerId: String): Map<String, List<JeffreyKillPath>> {
            val pathsByRoot = capturedCountriesByRoot.mapNotNull { (rootCountryId, countryIds) ->
                val path = countryIds.toKillPath(rootCountryId) ?: return@mapNotNull null
                rootCountryId to listOf(path)
            }.toMap()

            val finalTargetPath = pathsByRoot.values
                .flatten()
                .filter { path -> path.attackedCountries.any { country -> country.countryId in targetCountryIds } }
                .maxByOrNull { path -> path.attackedCountries.count { country -> country.countryId in targetCountryIds } }
            finalTargetPath?.markKilledPlayer(targetPlayerId)
            return pathsByRoot
        }

        private fun List<AttackedCountry>.toKillPath(rootCountryId: String): JeffreyKillPath? {
            var previousPath: JeffreyKillPath? = null
            forEach { attackedCountry ->
                previousPath = JeffreyKillPath(
                    startCountryId = rootCountryId,
                    previousPath = previousPath,
                    attackedCountry = attackedCountry,
                )
            }
            return previousPath
        }
    }

    private data class SearchNode(
        val countryId: String,
        val rootCountryId: String,
        val addedCost: Int,
        val path: List<String>,
        val costByCountryId: Map<String, Int> = emptyMap(),
    ) {
        val stateKey: String
            get() = "$rootCountryId|$countryId"
    }

    private data class Connection(
        val rootCountryId: String,
        val path: List<String>,
        val costByCountryId: Map<String, Int>,
    )

    private fun MutableList<SearchNode>.removeCheapest(): SearchNode {
        val cheapestIndex = indices.minBy { index -> this[index].addedCost }
        return removeAt(cheapestIndex)
    }

    private val CountryState.attackCost: Int
        get() = troopCount + CAPTURE_COST

    private companion object {
        const val CAPTURE_COST = 1
    }
}

package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Finds cheapest linear attack paths. This helper does not build trees or make strategy choices.
 */
class AttackPathFinder {
    /**
     * Returns the cheapest valid path for each reachable destination target.
     */
    fun candidatePaths(
        sources: List<AttackPathSource>,
        targetCountryIds: Set<String>,
        board: AttackBoard,
        rules: AttackPathRules = AttackPathRules(),
    ): List<AttackPath> {
        if (sources.isEmpty() || targetCountryIds.isEmpty()) {
            return emptyList()
        }

        val openNodes = sources
            .filter { source -> source.countryId in board.countries }
            .map { source ->
                SearchNode(
                    countryId = source.countryId,
                    sourceCountryId = source.countryId,
                    rootCountryId = source.rootCountryId,
                    availableTroops = source.availableTroops,
                    currentCostFromRoot = source.currentCostFromRoot,
                    draftedTroops = source.draftedTroops,
                    pathTargets = emptyList(),
                    captureCost = 0,
                    draftedTroopsUsed = 0,
                    cost = 0,
                    depth = 0,
                )
            }
            .toMutableList()
        val bestCostByState = openNodes.associate { node -> node.stateKey to 0 }.toMutableMap()
        val bestPathBySourceAndTarget = mutableMapOf<String, AttackPath>()

        while (openNodes.isNotEmpty()) {
            val node = openNodes.removeCheapest()
            if (node.countryId in targetCountryIds && node.pathTargets.isNotEmpty()) {
                if (node.sourceTargetKey !in bestPathBySourceAndTarget) {
                    bestPathBySourceAndTarget[node.sourceTargetKey] = AttackPath(
                        sourceCountryId = node.sourceCountryId,
                        rootCountryId = node.rootCountryId,
                        availableTroops = node.availableTroops,
                        currentCostFromRoot = node.currentCostFromRoot,
                        draftedTroops = node.draftedTroops,
                        captureCost = node.captureCost,
                        draftedTroopsUsed = node.draftedTroopsUsed,
                        cost = node.cost,
                        targets = node.pathTargets,
                    )
                }
                continue
            }
            if (rules.maxDepth != null && node.depth >= rules.maxDepth) {
                continue
            }

            board.connectedCountries[node.countryId].orEmpty().forEach { nextCountryId ->
                if (nextCountryId in rules.blockedCountryIds) {
                    return@forEach
                }
                val nextCountry = board.countries[nextCountryId] ?: return@forEach
                if (nextCountry.ownerId in rules.blockedOwnerIds) {
                    return@forEach
                }
                val nextCost = rules.costToCapture(nextCountry)
                val totalCaptureCost = node.captureCost + nextCost
                if (node.currentCostFromRoot + totalCaptureCost > node.availableTroops) {
                    return@forEach
                }
                val weightedPathCost = weightedPathCost(
                    source = node,
                    captureCost = totalCaptureCost,
                    draftedTroopMultiplier = rules.draftedTroopMultiplier,
                )
                val target = AttackTarget(
                    countryId = nextCountry.countryId,
                    attackCountryId = node.countryId,
                    ownerId = nextCountry.ownerId,
                    troops = nextCountry.troopCount,
                    cost = nextCost,
                )
                val nextNode = SearchNode(
                    countryId = nextCountryId,
                    sourceCountryId = node.sourceCountryId,
                    rootCountryId = node.rootCountryId,
                    availableTroops = node.availableTroops,
                    currentCostFromRoot = node.currentCostFromRoot,
                    draftedTroops = node.draftedTroops,
                    pathTargets = node.pathTargets + target,
                    captureCost = totalCaptureCost,
                    draftedTroopsUsed = draftedTroopsUsed(
                        source = node,
                        captureCost = totalCaptureCost,
                    ),
                    cost = weightedPathCost,
                    depth = node.depth + 1,
                )
                val previousBestCost = bestCostByState[nextNode.stateKey]
                if (previousBestCost == null || nextNode.cost < previousBestCost) {
                    bestCostByState[nextNode.stateKey] = nextNode.cost
                    openNodes += nextNode
                }
            }
        }

        return targetCountryIds.mapNotNull { targetCountryId ->
            bestPathBySourceAndTarget.values
                .filter { path -> path.targetCountryId == targetCountryId }
                .minWithOrNull(
                    compareBy<AttackPath>(
                        AttackPath::cost,
                        AttackPath::draftedTroopsUsed,
                        AttackPath::captureCost,
                        { path -> -path.currentCostFromRoot },
                        AttackPath::sourceCountryId,
                    )
                )
            }
            .sortedWith(
                compareBy<AttackPath>(
                    AttackPath::cost,
                    { path -> path.targetCountryId.orEmpty() },
                    { path -> -path.currentCostFromRoot },
                    AttackPath::sourceCountryId,
                )
        )
    }

    /**
     * Search frontier state for one source-to-country route.
     *
     * @property countryId Current country reached by this search node.
     * @property sourceCountryId Country where this candidate path began.
     * @property rootCountryId Original root whose troop budget pays for this route.
     * @property availableTroops Troop budget available from the root.
     * @property currentCostFromRoot Cost spent before this candidate path began.
     * @property draftedTroops Draft troops included in [availableTroops].
     * @property pathTargets Ordered targets captured to reach [countryId].
     * @property captureCost Raw capture cost of [pathTargets].
     * @property draftedTroopsUsed Draft troops consumed by [pathTargets].
     * @property cost Weighted cost of [pathTargets].
     * @property depth Number of captures made to reach [countryId].
     */
    private data class SearchNode(
        val countryId: String,
        val sourceCountryId: String,
        val rootCountryId: String,
        val availableTroops: Int,
        val currentCostFromRoot: Int,
        val draftedTroops: Int,
        val pathTargets: List<AttackTarget>,
        val captureCost: Int,
        val draftedTroopsUsed: Int,
        val cost: Int,
        val depth: Int,
    ) {
        val stateKey: String
            get() = "$sourceCountryId|$countryId"

        val sourceTargetKey: String
            get() = "$sourceCountryId|$countryId"

        val existingTroopBudget: Int
            get() = availableTroops - draftedTroops
    }

    private fun MutableList<SearchNode>.removeCheapest(): SearchNode {
        val cheapestIndex = indices.minWith(
            compareBy<Int> { index -> this[index].cost }
                .thenBy { index -> this[index].countryId }
                .thenBy { index -> this[index].sourceCountryId }
        )
        return removeAt(cheapestIndex)
    }

    private fun weightedPathCost(
        source: SearchNode,
        captureCost: Int,
        draftedTroopMultiplier: Int,
    ): Int =
        weightedCost(
            usedTroops = source.currentCostFromRoot + captureCost,
            existingTroopBudget = source.existingTroopBudget,
            draftedTroopMultiplier = draftedTroopMultiplier,
        ) - weightedCost(
            usedTroops = source.currentCostFromRoot,
            existingTroopBudget = source.existingTroopBudget,
            draftedTroopMultiplier = draftedTroopMultiplier,
        )

    private fun draftedTroopsUsed(
        source: SearchNode,
        captureCost: Int,
    ): Int {
        val draftedUsedBefore = maxOf(0, source.currentCostFromRoot - source.existingTroopBudget)
        val draftedUsedAfter = maxOf(0, source.currentCostFromRoot + captureCost - source.existingTroopBudget)
        return draftedUsedAfter - draftedUsedBefore
    }

    private fun weightedCost(
        usedTroops: Int,
        existingTroopBudget: Int,
        draftedTroopMultiplier: Int,
    ): Int {
        val draftedTroopsUsed = maxOf(0, usedTroops - existingTroopBudget)
        val existingTroopsUsed = usedTroops - draftedTroopsUsed
        return existingTroopsUsed + draftedTroopsUsed * draftedTroopMultiplier
    }
}

package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Builds a readable attack forest by repeatedly adding the best scored candidate path.
 *
 * @param pathFinder Finder used to generate candidate paths during forest growth.
 */
class AttackForestBuilder(
    private val pathFinder: AttackPathFinder = AttackPathFinder(),
) {
    /**
     * Builds a forest that connects reachable [targetCountryIds] and reports unreachable targets.
     */
    fun buildForest(
        roots: List<AttackForestRoot>,
        targetCountryIds: Set<String>,
        board: AttackBoard,
        rules: AttackForestRules = AttackForestRules(),
    ): AttackForest {
        if (roots.isEmpty() || targetCountryIds.isEmpty()) {
            return AttackForest(
                roots = emptyList(),
                unreachableCountryIds = targetCountryIds,
            )
        }

        val sortedRoots = roots
            .filter { root -> root.countryId in board.countries }
            .sortedWith(
                compareByDescending<AttackForestRoot> { root -> root.availableTroops }
                    .thenBy { root -> root.countryId }
            )
        if (sortedRoots.isEmpty()) {
            return AttackForest(
                roots = emptyList(),
                unreachableCountryIds = targetCountryIds,
            )
        }

        val forest = MutableAttackForest(board)
        forest.addRoot(sortedRoots.first())
        val unusedRoots = sortedRoots.drop(1).associateBy(AttackForestRoot::countryId).toMutableMap()
        val remainingTargets = targetCountryIds.toMutableSet()

        while (remainingTargets.isNotEmpty()) {
            val sources = forest.sources() + unusedRoots.values.map { root ->
                AttackPathSource(
                    countryId = root.countryId,
                    availableTroops = root.availableTroops,
                    draftedTroops = root.draftedTroops,
                )
            }
            val candidates = pathFinder.candidatePaths(
                sources = sources,
                targetCountryIds = remainingTargets,
                board = board,
                rules = rules.pathRules,
            )
            val bestPath = candidates.minWithOrNull(
                compareBy<AttackPath> { path -> score(path, forest, unusedRoots, rules) }
                    .thenBy(AttackPath::cost)
                    .thenBy { path -> path.targetCountryId.orEmpty() }
                    .thenBy(AttackPath::sourceCountryId)
            ) ?: break

            if (bestPath.sourceCountryId in unusedRoots) {
                forest.addRoot(unusedRoots.remove(bestPath.sourceCountryId) ?: break)
            }
            forest.addPath(bestPath)
            remainingTargets.removeAll(bestPath.capturedCountryIds.toSet())
        }

        return forest.toAttackForest(unreachableCountryIds = remainingTargets)
    }

    private fun score(
        path: AttackPath,
        forest: MutableAttackForest,
        unusedRoots: Map<String, AttackForestRoot>,
        rules: AttackForestRules,
    ): Int {
        val branchPenalty = if (forest.isBranch(path.sourceCountryId)) rules.branchPenalty else 0
        val rootSwitchPenalty = if (path.sourceCountryId in unusedRoots) rules.rootSwitchPenalty else 0
        return path.cost + branchPenalty + rootSwitchPenalty
    }

    /**
     * Mutable working representation used while candidate paths are stitched into trees.
     */
    private class MutableAttackForest(
        private val board: AttackBoard,
    ) {
        private val roots = mutableListOf<MutableAttackTarget>()
        private val nodeByCountryId = mutableMapOf<String, MutableAttackTarget>()

        fun addRoot(root: AttackForestRoot) {
            if (root.countryId in nodeByCountryId) {
                return
            }
            val country = board.countries[root.countryId] ?: return
            val node = MutableAttackTarget(
                countryId = root.countryId,
                attackCountryId = null,
                ownerId = country.ownerId,
                troops = 0,
                cost = 0,
                availableTroops = root.availableTroops,
                currentCostFromRoot = 0,
                draftedTroops = root.draftedTroops,
                rootCountryId = root.countryId,
            )
            roots += node
            nodeByCountryId[root.countryId] = node
        }

        fun addPath(path: AttackPath) {
            var parent = nodeByCountryId[path.sourceCountryId] ?: return
            var aggregateCost = parent.currentCostFromRoot
            path.targets.forEach { target ->
                val existingNode = nodeByCountryId[target.countryId]
                if (existingNode != null) {
                    parent = existingNode
                    aggregateCost = existingNode.currentCostFromRoot
                    return@forEach
                }
                aggregateCost += target.cost
                val node = MutableAttackTarget(
                    countryId = target.countryId,
                    attackCountryId = parent.countryId,
                    ownerId = target.ownerId,
                    troops = target.troops,
                    cost = target.cost,
                    availableTroops = path.availableTroops,
                    currentCostFromRoot = aggregateCost,
                    draftedTroops = path.draftedTroops,
                    rootCountryId = path.rootCountryId,
                )
                parent.targets += node
                nodeByCountryId[target.countryId] = node
                parent = node
            }
        }

        fun sources(): List<AttackPathSource> =
            nodeByCountryId.values.map { node ->
                AttackPathSource(
                    countryId = node.countryId,
                    rootCountryId = node.rootCountryId,
                    availableTroops = node.availableTroops,
                    currentCostFromRoot = node.currentCostFromRoot,
                    draftedTroops = node.draftedTroops,
                )
            }

        fun isBranch(countryId: String): Boolean =
            nodeByCountryId[countryId]?.targets?.isNotEmpty() == true

        fun toAttackForest(unreachableCountryIds: Set<String>): AttackForest =
            AttackForest(
                roots = roots.map(MutableAttackTarget::toAttackTarget),
                unreachableCountryIds = unreachableCountryIds,
            )
    }

    /**
     * Mutable attack tree node with path-planning metadata retained for future candidate sources.
     */
    private class MutableAttackTarget(
        val countryId: String,
        val attackCountryId: String?,
        val ownerId: String,
        val troops: Int,
        val cost: Int,
        val availableTroops: Int,
        val currentCostFromRoot: Int,
        val draftedTroops: Int,
        val rootCountryId: String,
        val targets: MutableList<MutableAttackTarget> = mutableListOf(),
    ) {
        fun toAttackTarget(): AttackTarget =
            AttackTarget(
                countryId = countryId,
                attackCountryId = attackCountryId,
                ownerId = ownerId,
                troops = troops,
                cost = cost,
                targets = targets.map(MutableAttackTarget::toAttackTarget),
            )
    }
}

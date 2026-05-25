package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Shared execution helpers for objectives that follow an [AttackForest].
 */
object AttackForestExecutor {
    /**
     * Planned targets in executable order, preferring smaller sibling branches before larger ones.
     */
    fun executionTargets(forest: AttackForest): List<AttackTarget> =
        forest.branchCostExecutionTargets()

    /**
     * Finds the target represented by an attack edge.
     */
    fun targetForAttack(
        forest: AttackForest,
        attackerCountryId: String,
        defenderCountryId: String,
    ): AttackTarget? =
        forest.executionTargets().firstOrNull { target ->
            target.attackCountryId == attackerCountryId &&
                target.countryId == defenderCountryId
        }

    /**
     * Creates the adjustment that returns excess troops from a completed branch to its attacker.
     */
    fun adjustMoveAfterConquer(
        forest: AttackForest,
        lastAction: GameAction.AttackCountry,
        countryStates: Map<String, CountryState>,
        playerId: String,
        nextActionIndex: Int,
    ): GameAction.AdjustAttackMove? {
        if (!lastAction.conquered) {
            return null
        }
        val target = targetForAttack(
            forest = forest,
            attackerCountryId = lastAction.attackerCountry,
            defenderCountryId = lastAction.defenderCountry,
        ) ?: return null
        if (target.hasLiveChildTarget(countryStates, playerId)) {
            return null
        }

        val attacker = countryStates[lastAction.attackerCountry] ?: return null
        val defender = countryStates[lastAction.defenderCountry] ?: return null
        if (attacker.ownerId != playerId || defender.ownerId != playerId) {
            return null
        }

        val movableTroops = attacker.troopCount + defender.troopCount
        if (movableTroops <= 2) {
            return null
        }

        val movedTroops = target.requiredTroopsForSubtree()
            .coerceIn(1, movableTroops - 1)
        if (defender.troopCount <= movedTroops) {
            return null
        }

        return GameAction.AdjustAttackMove(
            actionIndex = nextActionIndex,
            attackerCountry = lastAction.attackerCountry,
            defenderCountry = lastAction.defenderCountry,
            remainingTroops = movableTroops - movedTroops,
            movedTroops = movedTroops,
            playerId = playerId,
        )
    }

    private fun AttackTarget.hasLiveChildTarget(
        countryStates: Map<String, CountryState>,
        playerId: String,
    ): Boolean =
        targets.any { child ->
            countryStates[child.countryId]?.ownerId != playerId
        }
}

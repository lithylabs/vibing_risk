package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*

/**
 * Executes a full-player kill candidate planned with [AttackForest].
 *
 * The objective only receives candidates that can reach every country owned by the target player
 * and that satisfy the kill affordability buffer. During draft, it spends troops into root
 * countries that are still below their required troop counts, one root at a time. During attack,
 * it scans the stored forest execution order, which prefers smaller sibling branches, and attacks
 * the first live target whose attacker is still owned by Jeffrey, defender is still an enemy, the
 * countries are adjacent, and the full-battle win odds are at least 90%. When a conquered target
 * completes a branch, the objective emits an immediate adjust move that returns excess troops to
 * the attacker while leaving the shared forest safety reserve on the captured country.
 *
 * If an attack fails or no valid forest attack remains, the objective stops. A later AI pass may
 * build a new kill candidate from the updated board.
 */
class JeffreyKillPlayerObjective(
    private val candidate: JeffreyKillCandidate?,
    reason: String,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyKillGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = reason
    private var attackFailed: Boolean = false
    private var pendingAttackMove: GameAction.AdjustAttackMove? = null

    override fun commentReason(session: JeffreyAiSession): String =
        candidate?.let { candidate ->
            "totalCost=${candidate.totalCost}, buffer=${candidate.buffer}, roots=${candidate.rootPlans.size}, targets=${remainingTargetCountryIds(session, candidate).size}"
        } ?: statusReason.orEmpty()

    override fun commentDecision(session: JeffreyAiSession): String? =
        candidate?.let { candidate ->
            pendingAttackMove?.let { action -> "${action.defenderCountry} -> ${action.attackerCountry}" }
                ?: nextAttackTarget(session, candidate)?.let { target -> "${target.attackCountryId} -> ${target.countryId}" }
                ?: nextDraftPlan(session, candidate)?.rootCountryId
                ?: candidate.killedPlayerId
        }

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus {
        val candidate = candidate ?: return AiObjectiveStatus.NoAction
        if (
            lastAction is GameAction.AdjustAttackMove &&
            pendingAttackMove?.attackerCountry == lastAction.attackerCountry &&
            pendingAttackMove?.defenderCountry == lastAction.defenderCountry
        ) {
            pendingAttackMove = null
        }
        if (
            lastAction is GameAction.AttackCountry &&
            AttackForestExecutor.targetForAttack(
                forest = candidate.forest,
                attackerCountryId = lastAction.attackerCountry,
                defenderCountryId = lastAction.defenderCountry,
            ) != null &&
            !lastAction.conquered
        ) {
            attackFailed = true
            statusReason = "kill attack failed"
            return AiObjectiveStatus.NoAction
        }
        if (
            lastAction is GameAction.AttackCountry &&
            pendingAttackMove == null
        ) {
            pendingAttackMove = AttackForestExecutor.adjustMoveAfterConquer(
                forest = candidate.forest,
                lastAction = lastAction,
                countryStates = session.context.countryStates,
                playerId = session.memory.playerId,
                nextActionIndex = session.context.nextActionIndex,
            )
        }
        if (attackFailed) {
            return AiObjectiveStatus.NoAction
        }
        if (remainingTargetCountryIds(session, candidate).isEmpty()) {
            statusReason = "player killed"
            return AiObjectiveStatus.Success
        }

        return when (session.context.phase) {
            TurnPhase.Draft -> when {
                nextDraftPlan(session, candidate) != null -> AiObjectiveStatus.Active
                session.context.draftTroopsRemaining <= 0 -> {
                    statusReason = "draft complete"
                    AiObjectiveStatus.Success
                }
                else -> {
                    statusReason = "kill does not need draft"
                    AiObjectiveStatus.Success
                }
            }
            TurnPhase.Attack -> {
                if (pendingAttackMove != null || nextAttackTarget(session, candidate) != null) {
                    AiObjectiveStatus.Active
                } else {
                    statusReason = "no valid kill attack"
                    AiObjectiveStatus.NoAction
                }
            }
            TurnPhase.Fortify -> AiObjectiveStatus.NoAction
        }
    }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val candidate = candidate ?: return null
        val rootPlan = nextDraftPlan(session, candidate) ?: return null
        val root = session.context.countryStates[rootPlan.rootCountryId] ?: return null
        val draftTroops = minOf(
            session.context.draftTroopsRemaining,
            (rootPlan.requiredTroops - root.troopCount).coerceAtLeast(0),
        )
        if (draftTroops <= 0) {
            return null
        }
        return GameAction.AdjustDraftTroops(
            actionIndex = session.context.nextActionIndex,
            country = rootPlan.rootCountryId,
            numberTroops = draftTroops,
            playerId = session.memory.playerId,
        )
    }

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val candidate = candidate ?: return null
        pendingAttackMove?.let { action -> return action }
        val target = nextAttackTarget(session, candidate) ?: return null
        val attackCountryId = target.attackCountryId ?: return null
        return GameAction.AttackCountry(
            actionIndex = session.context.nextActionIndex,
            attackerCountry = attackCountryId,
            defenderCountry = target.countryId,
            playerId = session.memory.playerId,
        )
    }

    private fun nextDraftPlan(
        session: JeffreyAiSession,
        candidate: JeffreyKillCandidate,
    ): JeffreyKillRootPlan? {
        if (session.context.phase != TurnPhase.Draft || session.context.draftTroopsRemaining <= 0) {
            return null
        }
        return candidate.rootPlans.firstOrNull { rootPlan ->
            val root = session.context.countryStates[rootPlan.rootCountryId] ?: return@firstOrNull false
            root.ownerId == session.memory.playerId &&
                root.troopCount < rootPlan.requiredTroops
        }
    }

    private fun nextAttackTarget(
        session: JeffreyAiSession,
        candidate: JeffreyKillCandidate,
    ): AttackTarget? {
        if (session.context.phase != TurnPhase.Attack) {
            return null
        }
        return AttackForestExecutor.executionTargets(candidate.forest).firstOrNull { target ->
            val attack = currentAttack(session, target) ?: return@firstOrNull false
            attack.winProbability >= MIN_KILL_WIN_PROBABILITY
        }
    }

    private fun currentAttack(
        session: JeffreyAiSession,
        target: AttackTarget,
    ): CurrentKillAttack? {
        val attackCountryId = target.attackCountryId ?: return null
        val attacker = session.context.countryStates[attackCountryId] ?: return null
        val defender = session.context.countryStates[target.countryId] ?: return null
        if (
            attacker.ownerId != session.memory.playerId ||
            defender.ownerId == session.memory.playerId ||
            target.countryId !in session.context.adjacentCountryIdsByCountry[attackCountryId].orEmpty() ||
            attacker.troopCount <= 1 ||
            defender.troopCount <= 0
        ) {
            return null
        }
        return CurrentKillAttack(
            attacker = attacker,
            defender = defender,
            winProbability = CombatHandler.getOdds(
                attackerTotal = attacker.troopCount - 1,
                defenderTotal = defender.troopCount,
            ).percentWin / 100.0,
        )
    }

    private fun remainingTargetCountryIds(
        session: JeffreyAiSession,
        candidate: JeffreyKillCandidate,
    ): Set<String> =
        candidate.targetCountryIds
            .filter { countryId -> session.context.countryStates[countryId]?.ownerId == candidate.killedPlayerId }
            .toSet()

    private companion object {
        const val MIN_KILL_WIN_PROBABILITY = 0.90
    }
}

private data class CurrentKillAttack(
    val attacker: CountryState,
    val defender: CountryState,
    val winProbability: Double,
)

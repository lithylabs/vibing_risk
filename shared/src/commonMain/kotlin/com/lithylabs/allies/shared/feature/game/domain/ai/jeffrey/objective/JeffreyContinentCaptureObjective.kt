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
 * Captures a selected continent one ranked attack at a time.
 *
 * The plan stores one [AttackForest] built from all Jeffrey-owned countries on the board toward
 * the unowned countries in the selected continent. The forest is a ranking tool, not a commitment
 * to complete the continent. During draft and attack, the objective scans the stored forest's
 * cheapest execution order and uses the first live target that passes the phase rules.
 *
 * Draft is only used to make the cheapest currently reachable target pass the 90% combat
 * probability check. If the target already has 90% odds, capture skips draft so the turn can move
 * directly to attack. During attack, a target is valid when the attacker and defender are still
 * adjacent enemies, Jeffrey's owned troops inside the continent exceed the defender troops by at
 * least ten, and the full-battle odds are at least 90%. Forest execution prefers smaller sibling
 * branches, and completed leaf branches can return excess troops with an immediate adjust move.
 */
class JeffreyContinentCaptureObjective(
    private val plan: JeffreyContinentCapturePlan?,
    unavailableReason: String,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyContinentGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = plan?.let { plan ->
        "continent=${plan.continentId}, roots=${plan.rootCountryIds.size}, targets=${plan.unownedContinentCountryIds.size}, ownedContinentTroops=${plan.startOwnedContinentTroops}"
    } ?: unavailableReason
    private var pendingAttackMove: GameAction.AdjustAttackMove? = null

    override fun commentReason(session: JeffreyAiSession): String =
        plan?.let { plan ->
            "roots=${plan.rootCountryIds.size}, targets=${currentUnownedContinentCountryIds(session, plan).size}, ownedContinentTroops=${currentOwnedContinentTroops(session, plan)}"
        } ?: statusReason.orEmpty()

    override fun commentDecision(session: JeffreyAiSession): String? =
        plan?.let { plan ->
            pendingAttackMove?.let { action -> "${action.defenderCountry} -> ${action.attackerCountry}" }
                ?: nextAttackTarget(session, plan)?.let { target -> "${target.attackCountryId} -> ${target.countryId}" }
                ?: nextDraftTarget(session, plan)?.let { target -> "${target.attackCountryId} -> ${target.countryId}" }
        }

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus {
        val plan = plan ?: return AiObjectiveStatus.NoAction
        if (session.context.playerConquered) {
            statusReason = "card already captured this turn"
            return AiObjectiveStatus.Success
        }
        if (
            lastAction is GameAction.AdjustAttackMove &&
            pendingAttackMove?.attackerCountry == lastAction.attackerCountry &&
            pendingAttackMove?.defenderCountry == lastAction.defenderCountry
        ) {
            pendingAttackMove = null
        }
        if (
            lastAction is GameAction.AttackCountry &&
            pendingAttackMove == null
        ) {
            pendingAttackMove = AttackForestExecutor.adjustMoveAfterConquer(
                forest = plan.forest,
                lastAction = lastAction,
                countryStates = session.context.countryStates,
                playerId = session.memory.playerId,
                nextActionIndex = session.context.nextActionIndex,
            )
        }
        if (allContinentCountriesOwned(session, plan)) {
            statusReason = "continent captured"
            return AiObjectiveStatus.Success
        }
        return when (session.context.phase) {
            TurnPhase.Draft -> when {
                nextDraftTarget(session, plan) != null -> AiObjectiveStatus.Active
                session.context.draftTroopsRemaining <= 0 -> {
                    statusReason = "draft complete"
                    AiObjectiveStatus.Success
                }
                else -> {
                    statusReason = "capture does not need draft"
                    AiObjectiveStatus.Success
                }
            }
            TurnPhase.Attack -> {
                if (pendingAttackMove != null || nextAttackTarget(session, plan) != null) {
                    AiObjectiveStatus.Active
                } else {
                    statusReason = "no valid continent capture attack"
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
        val plan = plan ?: return null
        val target = nextDraftTarget(session, plan) ?: return null
        val attackCountryId = target.attackCountryId ?: return null
        return GameAction.AdjustDraftTroops(
            actionIndex = session.context.nextActionIndex,
            country = attackCountryId,
            numberTroops = session.context.draftTroopsRemaining,
            playerId = session.memory.playerId,
        )
    }

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val plan = plan ?: return null
        pendingAttackMove?.let { action -> return action }
        val target = nextAttackTarget(session, plan) ?: return null
        val attackCountryId = target.attackCountryId ?: return null
        return GameAction.AttackCountry(
            actionIndex = session.context.nextActionIndex,
            attackerCountry = attackCountryId,
            defenderCountry = target.countryId,
            playerId = session.memory.playerId,
        )
    }

    private fun nextDraftTarget(
        session: JeffreyAiSession,
        plan: JeffreyContinentCapturePlan,
    ): AttackTarget? {
        if (session.context.phase != TurnPhase.Draft || session.context.draftTroopsRemaining <= 0) {
            return null
        }
        return AttackForestExecutor.executionTargets(plan.forest).firstOrNull { target ->
            val attack = currentAttack(session, target) ?: return@firstOrNull false
            hasContinentCushion(session, plan, attack.defender.troopCount) &&
                canUseCaptureTarget(session, attack.defender.troopCount) &&
                attack.winProbability < MIN_CAPTURE_WIN_PROBABILITY &&
                winProbability(
                    attackerTroops = attack.attacker.troopCount + session.context.draftTroopsRemaining,
                    defenderTroops = attack.defender.troopCount,
                ) >= MIN_CAPTURE_WIN_PROBABILITY
        }
    }

    private fun nextAttackTarget(
        session: JeffreyAiSession,
        plan: JeffreyContinentCapturePlan,
    ): AttackTarget? {
        if (session.context.phase != TurnPhase.Attack) {
            return null
        }
        return AttackForestExecutor.executionTargets(plan.forest).firstOrNull { target ->
            val attack = currentAttack(session, target) ?: return@firstOrNull false
            hasContinentCushion(session, plan, attack.defender.troopCount) &&
                canUseCaptureTarget(session, attack.defender.troopCount) &&
                attack.winProbability >= MIN_CAPTURE_WIN_PROBABILITY
        }
    }

    private fun canUseCaptureTarget(
        session: JeffreyAiSession,
        defenderTroops: Int,
    ): Boolean =
        session.context.strandedGetCardTargets.isEmpty() || defenderTroops <= MAX_CAPTURE_TROOPS_WHEN_STRANDED_CARD_EXISTS

    private fun currentAttack(
        session: JeffreyAiSession,
        target: AttackTarget,
    ): CurrentContinentCaptureAttack? {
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
        return CurrentContinentCaptureAttack(
            attacker = attacker,
            defender = defender,
            winProbability = winProbability(
                attackerTroops = attacker.troopCount,
                defenderTroops = defender.troopCount,
            ),
        )
    }

    private fun winProbability(
        attackerTroops: Int,
        defenderTroops: Int,
    ): Double {
        val availableAttackers = attackerTroops - 1
        return if (availableAttackers > 0 && defenderTroops > 0) {
            CombatHandler.getOdds(
                attackerTotal = availableAttackers,
                defenderTotal = defenderTroops,
            ).percentWin / 100.0
        } else {
            0.0
        }
    }

    private fun hasContinentCushion(
        session: JeffreyAiSession,
        plan: JeffreyContinentCapturePlan,
        defenderTroops: Int,
    ): Boolean =
        currentOwnedContinentTroops(session, plan) - defenderTroops >= MIN_CONTINENT_TROOP_CUSHION

    private fun allContinentCountriesOwned(
        session: JeffreyAiSession,
        plan: JeffreyContinentCapturePlan,
    ): Boolean =
        plan.allContinentCountryIds.all { countryId ->
            session.context.countryStates[countryId]?.ownerId == session.memory.playerId
        }

    private fun currentOwnedContinentTroops(
        session: JeffreyAiSession,
        plan: JeffreyContinentCapturePlan,
    ): Int =
        plan.allContinentCountryIds.sumOf { countryId ->
            val country = session.context.countryStates[countryId] ?: return@sumOf 0
            if (country.ownerId == session.memory.playerId) country.troopCount else 0
        }

    private fun currentUnownedContinentCountryIds(
        session: JeffreyAiSession,
        plan: JeffreyContinentCapturePlan,
    ): Set<String> =
        plan.allContinentCountryIds
            .filter { countryId -> session.context.countryStates[countryId]?.ownerId != session.memory.playerId }
            .toSet()

    private companion object {
        const val MIN_CAPTURE_WIN_PROBABILITY = 0.90
        const val MIN_CONTINENT_TROOP_CUSHION = 10
        const val MAX_CAPTURE_TROOPS_WHEN_STRANDED_CARD_EXISTS = 2
    }
}

private data class CurrentContinentCaptureAttack(
    val attacker: CountryState,
    val defender: CountryState,
    val winProbability: Double,
)

data class JeffreyContinentCapturePlan(
    val continentId: String,
    val allContinentCountryIds: Set<String>,
    val ownedContinentCountryIds: Set<String>,
    val unownedContinentCountryIds: Set<String>,
    val rootCountryIds: Set<String>,
    val forest: AttackForest,
    val startOwnedContinentTroops: Int,
)

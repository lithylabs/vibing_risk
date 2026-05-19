package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Goal to earn a card by capturing one cheap adjacent country.
 */
data object JeffreyGetCardGoal : AiGoal<JeffreyAiSession> {
    override fun createObjective(session: JeffreyAiSession): AiObjective<JeffreyAiSession> =
        pickTarget(session)
            ?.let(::JeffreyGetCardObjective)
            ?: InactiveAiObjective(
                goal = this,
                commentName = "GetCard",
                reason = noTargetReason(session),
            )

    private fun noTargetReason(session: JeffreyAiSession): String =
        if (session.context.legalAttacks.none { attack -> attack.defenderTroops in CHEAP_DEFENDER_TROOPS }) {
            "no cheap 1-2 troop capture target"
        } else if (session.context.phase == TurnPhase.Draft) {
            "cheap capture targets require more draft troops than available"
        } else {
            "cheap capture targets are not ready to attack"
        }

    private fun pickTarget(session: JeffreyAiSession): JeffreyGetCardTarget? {
        val draftTroopsRemaining = if (session.context.phase == TurnPhase.Draft) {
            session.context.draftTroopsRemaining
        } else {
            0
        }
        return session.context.legalAttacks
            .asSequence()
            .filter { attack -> attack.defenderTroops in CHEAP_DEFENDER_TROOPS }
            .map { attack ->
                JeffreyGetCardTarget(
                    attackerCountry = attack.attackerCountry,
                    defenderCountry = attack.defenderCountry,
                    defenderTroops = attack.defenderTroops,
                    attackerTroops = attack.attackerTroops,
                    requiredAttackerTroops = requiredAttackerTroops(attack.defenderTroops),
                    isInsidePickedContinent = attack.defenderCountry in session.context.pickedContinentCountryIds,
                )
            }
            .filter { target -> target.draftNeeded <= draftTroopsRemaining }
            .sortedWith(
                compareBy<JeffreyGetCardTarget>(
                    JeffreyGetCardTarget::defenderTroops,
                    { target -> !target.isInsidePickedContinent },
                    JeffreyGetCardTarget::draftNeeded,
                    { target -> -target.attackerTroops },
                )
            )
            .firstOrNull()
    }

    private fun requiredAttackerTroops(defenderTroops: Int): Int =
        when (defenderTroops) {
            1 -> REQUIRED_ATTACKERS_FOR_ONE_TROOP
            2 -> REQUIRED_ATTACKERS_FOR_TWO_TROOPS
            else -> Int.MAX_VALUE
        }

    private val CHEAP_DEFENDER_TROOPS = 1..2
    private const val REQUIRED_ATTACKERS_FOR_ONE_TROOP = 4
    private const val REQUIRED_ATTACKERS_FOR_TWO_TROOPS = 6
}

data class JeffreyGetCardTarget(
    val attackerCountry: String,
    val defenderCountry: String,
    val defenderTroops: Int,
    val attackerTroops: Int,
    val requiredAttackerTroops: Int,
    val isInsidePickedContinent: Boolean = false,
) {
    val draftNeeded: Int =
        (requiredAttackerTroops - attackerTroops).coerceAtLeast(0)
}

class JeffreyGetCardObjective(
    private val target: JeffreyGetCardTarget,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyGetCardGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = null
    override val commentName: String =
        "GetCard ${target.attackerCountry} -> ${target.defenderCountry}"

    override fun commentReason(session: JeffreyAiSession): String =
        "defenderTroops=${target.defenderTroops}, insidePickedContinent=${target.isInsidePickedContinent}, requiredAttackers=${target.requiredAttackerTroops}, draftNeeded=${draftNeeded(session)}"

    override fun getPhaseStrength(session: JeffreyAiSession): Int =
        if (status != AiObjectiveStatus.Active) {
            -1
        } else {
            when (session.context.phase) {
                TurnPhase.Draft -> draftPhaseStrength(session)
                TurnPhase.Attack -> attackPhaseStrength(session)
                TurnPhase.Fortify -> -1
            }
        }

    override fun evaluate(
        session: JeffreyAiSession,
        lastAction: GameAction,
    ): AiObjectiveEvaluation {
        if (
            lastAction is GameAction.AttackCountry &&
            lastAction.attackerCountry == target.attackerCountry &&
            lastAction.defenderCountry == target.defenderCountry
        ) {
            return if (lastAction.conquered) {
                AiObjectiveEvaluation(AiObjectiveStatus.Success, "captured card target")
            } else {
                AiObjectiveEvaluation(AiObjectiveStatus.Replace, "attack failed before card target was captured")
            }
        }

        if (targetNoLongerAvailable(session)) {
            return AiObjectiveEvaluation(AiObjectiveStatus.Replace, "card target is no longer available")
        }

        return AiObjectiveEvaluation(status, statusReason)
    }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction =
        GameAction.AdjustDraftTroops(
            actionIndex = session.context.nextActionIndex,
            country = target.attackerCountry,
            numberTroops = draftNeeded(session),
            playerId = session.memory.playerId,
        )

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction =
        GameAction.AttackCountry(
            actionIndex = session.context.nextActionIndex,
            attackerCountry = target.attackerCountry,
            defenderCountry = target.defenderCountry,
            playerId = session.memory.playerId,
        )

    private fun draftPhaseStrength(session: JeffreyAiSession): Int {
        val draftNeeded = draftNeeded(session)
        return if (draftNeeded in 1..session.context.draftTroopsRemaining) {
            if (target.defenderTroops == 1) ONE_TROOP_TARGET_DRAFT_STRENGTH else TWO_TROOP_TARGET_DRAFT_STRENGTH
        } else {
            -1
        }
    }

    private fun attackPhaseStrength(session: JeffreyAiSession): Int =
        if (
            currentTargetAttack(session)?.let { attack ->
                attack.attackerTroops >= target.requiredAttackerTroops
            } == true
        ) {
            if (target.defenderTroops == 1) ONE_TROOP_TARGET_ATTACK_STRENGTH else TWO_TROOP_TARGET_ATTACK_STRENGTH
        } else {
            -1
        }

    private fun draftNeeded(session: JeffreyAiSession): Int {
        val attackerTroops = currentAttackerTroops(session) ?: target.attackerTroops
        return (target.requiredAttackerTroops - attackerTroops).coerceAtLeast(0)
    }

    private fun currentAttackerTroops(session: JeffreyAiSession): Int? =
        currentTargetAttack(session)?.attackerTroops

    private fun currentTargetAttack(session: JeffreyAiSession): AiLegalAttack? =
        session.context.legalAttacks.firstOrNull { attack ->
            attack.attackerCountry == target.attackerCountry &&
                attack.defenderCountry == target.defenderCountry &&
                attack.defenderTroops == target.defenderTroops
        }

    private fun targetNoLongerAvailable(session: JeffreyAiSession): Boolean =
        session.context.phase == TurnPhase.Attack &&
            currentTargetAttack(session) == null

    private companion object {
        const val ONE_TROOP_TARGET_DRAFT_STRENGTH = 60
        const val TWO_TROOP_TARGET_DRAFT_STRENGTH = 50
        const val ONE_TROOP_TARGET_ATTACK_STRENGTH = 90
        const val TWO_TROOP_TARGET_ATTACK_STRENGTH = 80
    }
}

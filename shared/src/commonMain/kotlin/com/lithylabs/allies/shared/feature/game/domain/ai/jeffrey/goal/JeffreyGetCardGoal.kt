package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Goal to earn a card by capturing one cheap adjacent country.
 */
data object JeffreyGetCardGoal : AiGoal<JeffreyAiSession> {
    override fun createObjectives(session: JeffreyAiSession): List<AiObjective<JeffreyAiSession>> =
        listOf(
            JeffreyGetCardObjective(
                target = pickTarget(session),
                noTargetReason = noTargetReason(session),
            )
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
    private val target: JeffreyGetCardTarget?,
    private val noTargetReason: String? = null,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyGetCardGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = if (target == null) noTargetReason else null

    override fun commentReason(session: JeffreyAiSession): String =
        if (target == null) {
            noTargetReason.orEmpty()
        } else {
            val defenderTroopText = if (target.defenderTroops == 1) "one troop" else "${target.defenderTroops} troops"
            "$defenderTroopText, insidePickedContinent=${target.isInsidePickedContinent}, requiredAttackers=${target.requiredAttackerTroops}, draftNeeded=${draftNeeded(session)}"
        }

    override fun commentDecision(session: JeffreyAiSession): String? =
        target?.let { target -> "${target.attackerCountry} -> ${target.defenderCountry}" }

    override fun evaluate(
        session: JeffreyAiSession,
        lastAction: GameAction,
    ): AiObjectiveEvaluation {
        if (
            lastAction is GameAction.AttackCountry &&
            target != null &&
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
    ): GameAction? {
        val target = target ?: return null
        val draftNeeded = draftNeeded(session)
        return if (
            hasDraftAction(session) &&
            session.context.phase == TurnPhase.Draft &&
            draftNeeded in 1..session.context.draftTroopsRemaining
        ) {
            GameAction.AdjustDraftTroops(
                actionIndex = session.context.nextActionIndex,
                country = target.attackerCountry,
                numberTroops = draftNeeded,
                playerId = session.memory.playerId,
            )
        } else {
            null
        }
    }

    override fun hasDraftAction(session: JeffreyAiSession): Boolean {
        target ?: return false
        val draftNeeded = draftNeeded(session)
        return status.isOpen &&
            session.context.phase == TurnPhase.Draft &&
            draftNeeded in 1..session.context.draftTroopsRemaining
    }

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val target = target ?: return null
        return if (
            hasAttackAction(session)
        ) {
            GameAction.AttackCountry(
                actionIndex = session.context.nextActionIndex,
                attackerCountry = target.attackerCountry,
                defenderCountry = target.defenderCountry,
                playerId = session.memory.playerId,
            )
        } else {
            null
        }
    }

    override fun hasAttackAction(session: JeffreyAiSession): Boolean =
        target != null &&
            status.isOpen &&
            session.context.phase == TurnPhase.Attack &&
            targetReadyToAttack(session)

    private fun targetReadyToAttack(session: JeffreyAiSession): Boolean =
        currentTargetAttack(session)?.let { attack ->
            target != null && attack.attackerTroops >= target.requiredAttackerTroops
        } == true

    private fun draftNeeded(session: JeffreyAiSession): Int {
        val target = target ?: return 0
        val attackerTroops = currentAttackerTroops(session) ?: target.attackerTroops
        return (target.requiredAttackerTroops - attackerTroops).coerceAtLeast(0)
    }

    private fun currentAttackerTroops(session: JeffreyAiSession): Int? =
        currentTargetAttack(session)?.attackerTroops

    private fun currentTargetAttack(session: JeffreyAiSession): AiLegalAttack? =
        target?.let { target ->
        session.context.legalAttacks.firstOrNull { attack ->
            attack.attackerCountry == target.attackerCountry &&
                attack.defenderCountry == target.defenderCountry &&
                attack.defenderTroops == target.defenderTroops
        }
        }

    private fun targetNoLongerAvailable(session: JeffreyAiSession): Boolean =
        session.context.phase == TurnPhase.Attack &&
            target != null &&
            currentTargetAttack(session) == null
}

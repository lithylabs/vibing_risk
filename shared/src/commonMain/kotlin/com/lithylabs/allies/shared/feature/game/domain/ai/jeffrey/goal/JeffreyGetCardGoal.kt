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
                targets = JeffreyCheapCaptureTargets
                    .targets(session)
                    .filter { target -> target.isAvailableForCurrentPhase(session) },
                noTargetReason = noTargetReason(session),
            )
        )

    private fun noTargetReason(session: JeffreyAiSession): String =
        if (session.context.legalAttacks.none { attack -> attack.defenderTroops in JeffreyCheapCaptureTargets.CHEAP_DEFENDER_TROOPS }) {
            "no cheap 1-2 troop capture target"
        } else if (session.context.phase == TurnPhase.Draft) {
            "cheap capture targets require more draft troops than available"
        } else {
            "cheap capture targets are not ready to attack"
        }
}

/**
 * Goal to earn a card while advancing the currently selected continent claim.
 */
data object JeffreyContinentCardGoal : AiGoal<JeffreyAiSession> {
    override fun createObjectives(session: JeffreyAiSession): List<AiObjective<JeffreyAiSession>> =
        listOf(
            JeffreyContinentCardObjective(
                target = pickTarget(session),
                noTargetReason = noTargetReason(session),
            )
        )

    private fun pickTarget(session: JeffreyAiSession): JeffreyGetCardTarget? =
        JeffreyCheapCaptureTargets
            .targets(session)
            .filter { target -> target.isInsidePickedContinent }
            .filter { target -> target.isAvailableForCurrentPhase(session) }
            .firstOrNull()

    private fun noTargetReason(session: JeffreyAiSession): String =
        if (session.context.pickedContinentCountryIds.isEmpty()) {
            "no picked continent"
        } else if (session.context.legalAttacks.none { attack -> attack.defenderCountry in session.context.pickedContinentCountryIds }) {
            "no attack into picked continent"
        } else if (session.context.legalAttacks.none { attack ->
                attack.defenderCountry in session.context.pickedContinentCountryIds &&
                    attack.defenderTroops in JeffreyCheapCaptureTargets.CHEAP_DEFENDER_TROOPS
            }
        ) {
            "no cheap 1-2 troop capture target in picked continent"
        } else if (session.context.phase == TurnPhase.Draft) {
            "continent card target requires more draft troops than available"
        } else {
            "continent card target is not ready to attack"
        }
}

private object JeffreyCheapCaptureTargets {
    val CHEAP_DEFENDER_TROOPS = 1..2

    fun targets(session: JeffreyAiSession): List<JeffreyGetCardTarget> {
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
                    JeffreyGetCardTarget::draftNeeded,
                    { target -> -target.attackerTroops },
                    { target -> target.attackerCountry },
                    { target -> target.defenderCountry },
                )
            )
            .toList()
    }

    fun requiredAttackerTroops(defenderTroops: Int): Int =
        when (defenderTroops) {
            1 -> REQUIRED_ATTACKERS_FOR_ONE_TROOP
            2 -> REQUIRED_ATTACKERS_FOR_TWO_TROOPS
            else -> Int.MAX_VALUE
        }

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
    targets: List<JeffreyGetCardTarget>,
    private val noTargetReason: String? = null,
) : AiObjective<JeffreyAiSession> {
    constructor(
        target: JeffreyGetCardTarget?,
        noTargetReason: String? = null,
    ) : this(
        targets = listOfNotNull(target),
        noTargetReason = noTargetReason,
    )

    private val targets: MutableList<JeffreyGetCardTarget> = targets.toMutableList()

    override val goal: AiGoal<JeffreyAiSession> = JeffreyGetCardGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = if (targets.isEmpty()) noTargetReason else null

    override fun commentReason(session: JeffreyAiSession): String =
        if (targets.isEmpty()) {
            noTargetReason.orEmpty()
        } else {
            val target = selectedTarget(session) ?: targets.first()
            val defenderTroopText = if (target.defenderTroops == 1) "one troop" else "${target.defenderTroops} troops"
            "$defenderTroopText, options=${targets.size}, insidePickedContinent=${target.isInsidePickedContinent}, requiredAttackers=${target.requiredAttackerTroops}, draftNeeded=${target.draftNeeded(session)}"
        }

    override fun commentDecision(session: JeffreyAiSession): String? =
        selectedTarget(session)?.let { target -> "${target.attackerCountry} -> ${target.defenderCountry}" }

    override fun evaluate(
        session: JeffreyAiSession,
        lastAction: GameAction,
    ): AiObjectiveEvaluation {
        val target = targets.firstOrNull { target ->
            lastAction is GameAction.AttackCountry &&
                lastAction.attackerCountry == target.attackerCountry &&
                lastAction.defenderCountry == target.defenderCountry
        }
        if (
            lastAction is GameAction.AttackCountry &&
            target != null &&
            lastAction.attackerCountry == target.attackerCountry &&
            lastAction.defenderCountry == target.defenderCountry
        ) {
            return if (lastAction.conquered) {
                AiObjectiveEvaluation(AiObjectiveStatus.Success, "captured card target")
            } else {
                targets.remove(target)
                if (targets.isEmpty()) {
                    AiObjectiveEvaluation(AiObjectiveStatus.Replace, "all card attacks failed")
                } else {
                    AiObjectiveEvaluation(AiObjectiveStatus.Active, "card attack failed, trying next target")
                }
            }
        }

        removeUnavailableTargets(session)
        if (targets.isEmpty()) {
            return AiObjectiveEvaluation(AiObjectiveStatus.Replace, "card target is no longer available")
        }

        return AiObjectiveEvaluation(status, statusReason)
    }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val target = selectedTarget(session) ?: return null
        val draftNeeded = target.draftNeeded(session)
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
        val target = selectedTarget(session) ?: return false
        val draftNeeded = target.draftNeeded(session)
        return status.isOpen &&
            session.context.phase == TurnPhase.Draft &&
            draftNeeded in 1..session.context.draftTroopsRemaining
    }

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val target = selectedTarget(session) ?: return null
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
        status.isOpen &&
            session.context.phase == TurnPhase.Attack &&
            selectedTarget(session)?.isReadyToAttack(session) == true

    private fun selectedTarget(session: JeffreyAiSession): JeffreyGetCardTarget? =
        targets.firstOrNull { target -> target.isAvailableForCurrentPhase(session) }

    private fun removeUnavailableTargets(session: JeffreyAiSession) {
        if (session.context.phase == TurnPhase.Attack) {
            targets.removeAll { target -> target.currentTargetAttack(session) == null }
        }
    }
}

class JeffreyContinentCardObjective(
    private val target: JeffreyGetCardTarget?,
    private val noTargetReason: String? = null,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyContinentCardGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = if (target == null) noTargetReason else null

    override fun commentReason(session: JeffreyAiSession): String =
        if (target == null) {
            noTargetReason.orEmpty()
        } else {
            val defenderTroopText = if (target.defenderTroops == 1) "one troop" else "${target.defenderTroops} troops"
            "$defenderTroopText, requiredAttackers=${target.requiredAttackerTroops}, draftNeeded=${target.draftNeeded(session)}"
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
                AiObjectiveEvaluation(AiObjectiveStatus.Success, "captured continent card target")
            } else {
                AiObjectiveEvaluation(AiObjectiveStatus.Failed, "continent card attack failed")
            }
        }

        if (
            session.context.phase == TurnPhase.Attack &&
            target != null &&
            target.currentTargetAttack(session) == null
        ) {
            return AiObjectiveEvaluation(AiObjectiveStatus.Failed, "continent card target is no longer available")
        }

        return AiObjectiveEvaluation(status, statusReason)
    }

    override fun hasDraftAction(session: JeffreyAiSession): Boolean {
        val target = target ?: return false
        val draftNeeded = target.draftNeeded(session)
        return status.isOpen &&
            session.context.phase == TurnPhase.Draft &&
            draftNeeded in 1..session.context.draftTroopsRemaining
    }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val target = target ?: return null
        val draftNeeded = target.draftNeeded(session)
        return if (hasDraftAction(session)) {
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

    override fun hasAttackAction(session: JeffreyAiSession): Boolean =
        target != null &&
            status.isOpen &&
            session.context.phase == TurnPhase.Attack &&
            target.isReadyToAttack(session)

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? =
        if (hasAttackAction(session) && target != null) {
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

private fun JeffreyGetCardTarget.isAvailableForCurrentPhase(session: JeffreyAiSession): Boolean =
    when (session.context.phase) {
        TurnPhase.Draft -> draftNeeded(session) <= session.context.draftTroopsRemaining
        TurnPhase.Attack -> isReadyToAttack(session)
        TurnPhase.Fortify -> false
    }

private fun JeffreyGetCardTarget.isReadyToAttack(session: JeffreyAiSession): Boolean =
    currentTargetAttack(session)?.let { attack ->
        attack.attackerTroops >= requiredAttackerTroops
    } == true

private fun JeffreyGetCardTarget.draftNeeded(session: JeffreyAiSession): Int {
    val attackerTroops = currentTargetAttack(session)?.attackerTroops ?: attackerTroops
    return (requiredAttackerTroops - attackerTroops).coerceAtLeast(0)
}

private fun JeffreyGetCardTarget.currentTargetAttack(session: JeffreyAiSession): AiLegalAttack? =
    session.context.legalAttacks.firstOrNull { attack ->
        attack.attackerCountry == attackerCountry &&
            attack.defenderCountry == defenderCountry &&
            attack.defenderTroops == defenderTroops
    }

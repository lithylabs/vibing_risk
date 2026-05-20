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
                    .filter { target -> target.isCandidateForCurrentPhase(session) },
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
            .filter { target -> target.isCandidateForCurrentPhase(session) }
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
    private var capturedCardTarget: Boolean = false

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

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus {
        if (capturedCardTarget) {
            return AiObjectiveStatus.Success
        }

        val continentCardStatus = objectives
            .filterIsInstance<JeffreyContinentCardObjective>()
            .firstOrNull()
            ?.status
        if (continentCardStatus == AiObjectiveStatus.Active || continentCardStatus == AiObjectiveStatus.Success) {
            statusReason = "covered by ContinentCard"
            return AiObjectiveStatus.Success
        }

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
            if (lastAction.conquered) {
                capturedCardTarget = true
                statusReason = "captured card target"
                return AiObjectiveStatus.Success
            } else {
                targets.remove(target)
                statusReason = if (targets.isEmpty()) {
                    "all card attacks failed"
                } else {
                    "card attack failed, trying next target"
                }
            }
        }

        removeUnavailableTargets(session)
        if (targets.isEmpty()) {
            statusReason = "card target is no longer available"
            return AiObjectiveStatus.NoAction
        }

        val selectedTarget = selectedTarget(session)
        return when (session.context.phase) {
            TurnPhase.Draft -> when {
                canDraft(session) -> AiObjectiveStatus.Active
                selectedTarget?.draftNeeded(session) == 0 -> {
                    statusReason = "card target already ready to attack"
                    AiObjectiveStatus.Success
                }
                else -> AiObjectiveStatus.NoAction
            }
            TurnPhase.Attack ->
                if (canAttack(session)) {
                    AiObjectiveStatus.Active
                } else {
                    AiObjectiveStatus.NoAction
                }
            TurnPhase.Fortify -> AiObjectiveStatus.NoAction
        }
    }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val target = selectedTarget(session) ?: return null
        val draftNeeded = target.draftNeeded(session)
        return if (
            canDraft(session) &&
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

    private fun canDraft(session: JeffreyAiSession): Boolean {
        val target = selectedTarget(session) ?: return false
        val draftNeeded = target.draftNeeded(session)
        return session.context.phase == TurnPhase.Draft &&
            draftNeeded in 1..session.context.draftTroopsRemaining
    }

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val target = selectedTarget(session) ?: return null
        return if (
            canAttack(session)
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

    private fun canAttack(session: JeffreyAiSession): Boolean =
        session.context.phase == TurnPhase.Attack &&
            selectedTarget(session)?.isReadyToAttack(session) == true

    private fun selectedTarget(session: JeffreyAiSession): JeffreyGetCardTarget? =
        when (session.context.phase) {
            TurnPhase.Draft -> targets.firstOrNull()
            TurnPhase.Attack -> targets.firstOrNull { target -> target.isReadyToAttack(session) }
            TurnPhase.Fortify -> null
        }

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
    private var targetSpent: Boolean = false
    private var capturedTarget: Boolean = false

    override fun commentReason(session: JeffreyAiSession): String =
        if (target == null) {
            noTargetReason.orEmpty()
        } else {
            val defenderTroopText = if (target.defenderTroops == 1) "one troop" else "${target.defenderTroops} troops"
            "$defenderTroopText, requiredAttackers=${target.requiredAttackerTroops}, draftNeeded=${target.draftNeeded(session)}"
        }

    override fun commentDecision(session: JeffreyAiSession): String? =
        target?.let { target -> "${target.attackerCountry} -> ${target.defenderCountry}" }

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus {
        if (capturedTarget) {
            return AiObjectiveStatus.Success
        }
        if (targetSpent) {
            return AiObjectiveStatus.NoAction
        }

        if (
            lastAction is GameAction.AttackCountry &&
            target != null &&
            lastAction.attackerCountry == target.attackerCountry &&
            lastAction.defenderCountry == target.defenderCountry
        ) {
            return if (lastAction.conquered) {
                capturedTarget = true
                statusReason = "captured continent card target"
                AiObjectiveStatus.Success
            } else {
                targetSpent = true
                statusReason = "continent card attack failed"
                AiObjectiveStatus.NoAction
            }
        }

        if (
            session.context.phase == TurnPhase.Attack &&
            target != null &&
            target.currentTargetAttack(session) == null
        ) {
            targetSpent = true
            statusReason = "continent card target is no longer available"
            return AiObjectiveStatus.NoAction
        }

        return when {
            target == null -> AiObjectiveStatus.NoAction
            target.isAvailableForCurrentPhase(session) -> AiObjectiveStatus.Active
            else -> AiObjectiveStatus.Success
        }
    }

    private fun canDraft(session: JeffreyAiSession): Boolean {
        val target = target ?: return false
        val draftNeeded = target.draftNeeded(session)
        return session.context.phase == TurnPhase.Draft &&
            draftNeeded in 1..session.context.draftTroopsRemaining
    }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val target = target ?: return null
        val draftNeeded = target.draftNeeded(session)
        return if (canDraft(session)) {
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

    private fun canAttack(session: JeffreyAiSession): Boolean =
        target != null &&
            session.context.phase == TurnPhase.Attack &&
            target.isReadyToAttack(session)

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? =
        if (canAttack(session) && target != null) {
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
        TurnPhase.Draft -> draftNeeded(session) in 1..session.context.draftTroopsRemaining
        TurnPhase.Attack -> isReadyToAttack(session)
        TurnPhase.Fortify -> false
    }

private fun JeffreyGetCardTarget.isCandidateForCurrentPhase(session: JeffreyAiSession): Boolean =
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

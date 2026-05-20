package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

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

package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

class JeffreyGetCardObjective(
    attackTargets: List<JeffreyGetCardTarget>,
    draftTargets: List<JeffreyGetCardTarget>,
    noTargetReason: String? = null,
) : AiObjective<JeffreyAiSession> {
    private val attackTargets: MutableList<JeffreyGetCardTarget> = attackTargets.toMutableList()
    private val draftTargets: MutableList<JeffreyGetCardTarget> = draftTargets.toMutableList()
    private var capturedCardTarget: Boolean = false
    private var selectedDraftCountry: String? = null

    override val goal: AiGoal<JeffreyAiSession> = JeffreyGetCardGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = if (attackTargets.isEmpty() && draftTargets.isEmpty()) noTargetReason else null

    override fun commentReason(session: JeffreyAiSession): String =
        selectedTarget(session)?.let { target ->
            "odds=${target.currentWinProbability(session).asPercent()}, options=${attackTargets.size}, draftOptions=${draftTargets.size}"
        } ?: statusReason.orEmpty()

    override fun commentDecision(session: JeffreyAiSession): String? =
        selectedTarget(session)?.let { target -> "${target.attackerCountry} -> ${target.defenderCountry}" }

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus {
        if (session.context.playerConquered || capturedCardTarget) {
            statusReason = "card already captured this turn"
            return AiObjectiveStatus.Success
        }

        val selectedDraftTarget = selectedDraftTarget(session)
        if (
            session.context.phase == TurnPhase.Draft &&
            lastAction is GameAction.AdjustDraftTroops &&
            selectedDraftCountry == null
        ) {
            statusReason = "higher priority draft already spent"
            return AiObjectiveStatus.Success
        }

        if (
            lastAction is GameAction.AdjustDraftTroops &&
            selectedDraftTarget != null &&
            lastAction.country == selectedDraftTarget.attackerCountry
        ) {
            selectedDraftCountry = lastAction.country
        }

        val attackedTarget = attackTargets.firstOrNull { target ->
            lastAction is GameAction.AttackCountry &&
                lastAction.attackerCountry == target.attackerCountry &&
                lastAction.defenderCountry == target.defenderCountry
        }
        if (lastAction is GameAction.AttackCountry && attackedTarget != null) {
            if (lastAction.conquered) {
                capturedCardTarget = true
                statusReason = "captured card target"
                return AiObjectiveStatus.Success
            }
            attackTargets.remove(attackedTarget)
            statusReason = if (attackTargets.isEmpty()) {
                "all card attacks failed"
            } else {
                "card attack failed, trying next target"
            }
        }

        removeUnavailableTargets(session)
        return when (session.context.phase) {
            TurnPhase.Draft -> when {
                canDraft(session) -> AiObjectiveStatus.Active
                selectedDraftTarget(session)?.needsTrade(session) == true -> {
                    statusReason = "waiting for trade resources"
                    AiObjectiveStatus.NoAction
                }
                else -> AiObjectiveStatus.Success
            }
            TurnPhase.Attack -> if (canAttack(session)) {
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
        val target = selectedDraftTarget(session) ?: return null
        if (!canDraft(session)) {
            return null
        }
        selectedDraftCountry = target.attackerCountry
        return GameAction.AdjustDraftTroops(
            actionIndex = session.context.nextActionIndex,
            country = target.attackerCountry,
            numberTroops = session.context.draftTroopsRemaining,
            playerId = session.memory.playerId,
        )
    }

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val target = selectedAttackTarget(session) ?: return null
        return if (canAttack(session)) {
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

    private fun canDraft(session: JeffreyAiSession): Boolean {
        val target = selectedDraftTarget(session) ?: return false
        return session.context.phase == TurnPhase.Draft &&
            session.context.draftTroopsRemaining > 0 &&
            target.winProbabilityWithAttackerTroops(target.attackerTroops + session.context.draftTroopsRemaining) >=
            JeffreyGetCardTargets.TARGET_DRAFT_WIN_PROBABILITY
    }

    private fun canAttack(session: JeffreyAiSession): Boolean =
        session.context.phase == TurnPhase.Attack &&
            selectedAttackTarget(session) != null

    private fun selectedTarget(session: JeffreyAiSession): JeffreyGetCardTarget? =
        when (session.context.phase) {
            TurnPhase.Draft -> selectedDraftTarget(session)
            TurnPhase.Attack -> selectedAttackTarget(session)
            TurnPhase.Fortify -> null
        }

    private fun selectedDraftTarget(session: JeffreyAiSession): JeffreyGetCardTarget? =
        draftTargets.firstOrNull { target -> target.currentTargetAttack(session) != null }

    private fun selectedAttackTarget(session: JeffreyAiSession): JeffreyGetCardTarget? =
        attackTargets.firstOrNull { target ->
            target.currentTargetAttack(session) != null &&
                target.currentWinProbability(session) >= JeffreyGetCardTargets.MIN_ATTACK_WIN_PROBABILITY
        }

    private fun removeUnavailableTargets(session: JeffreyAiSession) {
        if (session.context.phase == TurnPhase.Attack) {
            attackTargets.removeAll { target -> target.currentTargetAttack(session) == null }
        }
    }

    private fun JeffreyGetCardTarget.needsTrade(session: JeffreyAiSession): Boolean =
        session.context.draftTroopsRemaining > 0 &&
            winProbabilityWithAttackerTroops(attackerTroops + session.context.draftTroopsRemaining) <
            JeffreyGetCardTargets.TARGET_DRAFT_WIN_PROBABILITY &&
            winProbabilityWithAttackerTroops(attackerTroops + session.context.draftTroopsRemaining + session.context.cardResourceGain) >=
            JeffreyGetCardTargets.TARGET_DRAFT_WIN_PROBABILITY

    private fun Double.asPercent(): String =
        "${(this * 100).toInt()}%"
}

package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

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

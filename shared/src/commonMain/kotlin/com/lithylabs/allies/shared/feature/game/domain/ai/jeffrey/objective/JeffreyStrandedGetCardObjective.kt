package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Attacks cheap countries from stranded stacks to earn a card without using draft troops.
 */
class JeffreyStrandedGetCardObjective(
    noTargetReason: String,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyStrandedGetCardGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = noTargetReason

    override fun commentReason(session: JeffreyAiSession): String =
        selectedTarget(session)?.let { target ->
            "defenderTroops=${target.defenderTroops}, options=${session.context.strandedGetCardTargets.size}"
        } ?: statusReason.orEmpty()

    override fun commentDecision(session: JeffreyAiSession): String? =
        selectedTarget(session)?.let { target -> "${target.attackerCountry} -> ${target.defenderCountry}" }

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus {
        if (session.context.playerConquered) {
            statusReason = "card already captured this turn"
            return AiObjectiveStatus.Success
        }

        if (lastAction is GameAction.AttackCountry) {
            val target = session.context.strandedGetCardTargets.firstOrNull { target ->
                target.attackerCountry == lastAction.attackerCountry &&
                    target.defenderCountry == lastAction.defenderCountry
            }
            if (target != null) {
                return if (lastAction.conquered) {
                    session.context.strandedGetCardTargets.clear()
                    statusReason = "captured stranded card target"
                    AiObjectiveStatus.Success
                } else {
                    session.context.failedStrandedGetCardTargetKeys.add(target.key)
                    session.context.strandedGetCardTargets.remove(target)
                    removeUnavailableTargets(session)
                    statusReason = "stranded card attack failed"
                    if (selectedTarget(session) == null) {
                        AiObjectiveStatus.NoAction
                    } else {
                        AiObjectiveStatus.Active
                    }
                }
            }
        }

        removeUnavailableTargets(session)
        return when (session.context.phase) {
            TurnPhase.Draft -> AiObjectiveStatus.Success
            TurnPhase.Attack -> if (selectedTarget(session) != null) {
                AiObjectiveStatus.Active
            } else {
                AiObjectiveStatus.NoAction
            }
            TurnPhase.Fortify -> AiObjectiveStatus.NoAction
        }
    }

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val target = selectedTarget(session) ?: return null
        return GameAction.AttackCountry(
            actionIndex = session.context.nextActionIndex,
            attackerCountry = target.attackerCountry,
            defenderCountry = target.defenderCountry,
            playerId = session.memory.playerId,
        )
    }

    private fun selectedTarget(session: JeffreyAiSession): JeffreyStrandedGetCardTarget? =
        if (session.context.phase == TurnPhase.Attack && !session.context.playerConquered) {
            session.context.strandedGetCardTargets.firstOrNull { target -> target.currentLegalAttack(session) != null }
        } else {
            null
        }

    private fun removeUnavailableTargets(session: JeffreyAiSession) {
        if (session.context.phase == TurnPhase.Attack) {
            session.context.strandedGetCardTargets.removeAll { target -> target.currentLegalAttack(session) == null }
        }
    }

    private fun JeffreyStrandedGetCardTarget.currentLegalAttack(session: JeffreyAiSession): AiLegalAttack? =
        session.context.legalAttacks.firstOrNull { attack ->
            attack.attackerCountry == attackerCountry &&
                attack.defenderCountry == defenderCountry &&
                attack.defenderTroops == defenderTroops &&
                when (attack.defenderTroops) {
                    1 -> attack.attackerTroops >= 3
                    2 -> attack.attackerTroops >= 4
                    else -> false
                }
        }
}

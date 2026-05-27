package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Objective to attack randomly from the currently legal attacks that matched the objective's original candidates.
 */
class JeffreyRandomAttackObjective(
    val candidateAttacks: List<AiLegalAttack>,
    private val unavailableReason: String? = null,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyAttackRandomlyGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = unavailableReason

    override fun commentReason(session: JeffreyAiSession): String =
        if (canAttack(session)) {
            "fallback attack objective, availableAttacks=${availableAttacks(session).size}"
        } else {
            unavailableReason.orEmpty()
        }

    override fun commentDecision(session: JeffreyAiSession): String? =
        availableAttacks(session).firstOrNull()
            ?.let { attack -> "${attack.attackerCountry} -> ${attack.defenderCountry}" }

    private fun canAttack(session: JeffreyAiSession): Boolean =
        (
            session.context.phase == TurnPhase.Attack &&
            session.context.attackActionsThisTurn < MAX_ATTACKS_PER_TURN &&
            availableAttacks(session).isNotEmpty()
        )

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus =
        when {
            canAttack(session) -> AiObjectiveStatus.Active
            session.context.phase == TurnPhase.Attack -> {
                statusReason = "random attack objective no longer has attack work"
                AiObjectiveStatus.Success
            }
            else -> AiObjectiveStatus.NoAction
        }

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        if (!canAttack(session)) {
            return null
        }
        val attack = availableAttacks(session).random(random)
        return GameAction.AttackCountry(
            actionIndex = session.context.nextActionIndex,
            attackerCountry = attack.attackerCountry,
            defenderCountry = attack.defenderCountry,
            playerId = session.memory.playerId,
        )
    }

    private fun availableAttacks(session: JeffreyAiSession): List<AiLegalAttack> {
        val currentLegalAttacks = session.context.legalAttacks.toSet()
        return candidateAttacks.filter { attack -> attack in currentLegalAttacks }
    }

    private companion object {
        const val MAX_ATTACKS_PER_TURN = 3
    }
}

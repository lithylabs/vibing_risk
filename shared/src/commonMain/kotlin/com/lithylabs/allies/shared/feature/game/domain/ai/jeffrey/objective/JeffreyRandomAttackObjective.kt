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
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyAttackRandomlyGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = null
    override val commentName: String = "RandomAttack"

    override fun commentReason(session: JeffreyAiSession): String =
        "fallback attack objective, availableAttacks=${availableAttacks(session).size}"

    init {
        require(candidateAttacks.isNotEmpty()) { "RandomAttackObjective requires at least one candidate attack." }
    }

    override fun getPhaseStrength(session: JeffreyAiSession): Int =
        if (
            status == AiObjectiveStatus.Active &&
            session.context.phase == TurnPhase.Attack &&
            session.context.attackActionsThisTurn < MAX_ATTACKS_PER_TURN &&
            availableAttacks(session).isNotEmpty()
        ) {
            0
        } else {
            -1
        }

    override fun evaluate(
        session: JeffreyAiSession,
        lastAction: GameAction,
    ): AiObjectiveEvaluation =
        if (status == AiObjectiveStatus.Active && getPhaseStrength(session) < 0) {
            AiObjectiveEvaluation(AiObjectiveStatus.Success, "random attack objective no longer has attack work")
        } else {
            AiObjectiveEvaluation(status, statusReason)
        }

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction {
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

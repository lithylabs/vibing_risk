package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Plan to attack randomly from the currently legal attacks that matched the plan's original candidates.
 */
class JeffreyRandomAttackPlan(
    val candidateAttacks: List<AiLegalAttack>,
) : AiPlan<JeffreyAiSession> {
    override val strength: Int = 0

    init {
        require(candidateAttacks.isNotEmpty()) { "RandomAttackPlan requires at least one candidate attack." }
    }

    override fun isFeasible(session: JeffreyAiSession): Boolean =
        session.context.phase == TurnPhase.Attack &&
            session.context.attackActionsThisTurn < MAX_ATTACKS_PER_TURN &&
            availableAttacks(session).isNotEmpty()

    override fun createAction(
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

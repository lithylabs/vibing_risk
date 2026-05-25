package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Drafts into a committed outside source, then attacks the connector into a continent network.
 */
class JeffreyContinentConsolidateObjective(
    private val target: JeffreyContinentConsolidateTarget?,
    unavailableReason: String,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyContinentGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = target?.let { target ->
        "source=${target.attackerCountry}, connector=${target.defenderCountry}, network=${target.networkCountry}, sourceTroops=${target.attackerTroops}, connectorTroops=${target.defenderTroops}"
    } ?: unavailableReason
    private var targetSpent: Boolean = false

    override fun commentReason(session: JeffreyAiSession): String =
        target?.let { target ->
            "source=${target.attackerCountry}, connector=${target.defenderCountry}, network=${target.networkCountry}, drafting=${session.context.draftTroopsRemaining}"
        } ?: statusReason.orEmpty()

    override fun commentDecision(session: JeffreyAiSession): String? =
        target?.let { target -> "${target.attackerCountry} -> ${target.defenderCountry}" }

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus {
        if (target == null || targetSpent) {
            return AiObjectiveStatus.NoAction
        }
        if (
            lastAction is GameAction.AttackCountry &&
            lastAction.attackerCountry == target.attackerCountry &&
            lastAction.defenderCountry == target.defenderCountry
        ) {
            return if (lastAction.conquered) {
                statusReason = "consolidated continent network"
                AiObjectiveStatus.Success
            } else {
                targetSpent = true
                statusReason = "continent consolidate attack failed"
                AiObjectiveStatus.NoAction
            }
        }

        return when (session.context.phase) {
            TurnPhase.Draft -> when {
                canDraft(session) -> AiObjectiveStatus.Active
                session.context.draftTroopsRemaining <= 0 -> AiObjectiveStatus.Success
                else -> AiObjectiveStatus.NoAction
            }
            TurnPhase.Attack -> if (canAttack(session)) AiObjectiveStatus.Active else AiObjectiveStatus.NoAction
            TurnPhase.Fortify -> AiObjectiveStatus.NoAction
        }
    }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val target = target ?: return null
        if (!canDraft(session)) {
            return null
        }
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
        val target = target ?: return null
        if (!canAttack(session)) {
            return null
        }
        return GameAction.AttackCountry(
            actionIndex = session.context.nextActionIndex,
            attackerCountry = target.attackerCountry,
            defenderCountry = target.defenderCountry,
            playerId = session.memory.playerId,
        )
    }

    private fun canDraft(session: JeffreyAiSession): Boolean {
        val target = target ?: return false
        val attacker = session.context.countryStates[target.attackerCountry] ?: return false
        return session.context.phase == TurnPhase.Draft &&
            session.context.draftTroopsRemaining > 0 &&
            attacker.ownerId == session.memory.playerId
    }

    private fun canAttack(session: JeffreyAiSession): Boolean {
        val target = target ?: return false
        val attacker = session.context.countryStates[target.attackerCountry] ?: return false
        val defender = session.context.countryStates[target.defenderCountry] ?: return false
        val adjacentCountryIds = session.context.adjacentCountryIdsByCountry[target.attackerCountry].orEmpty()
        return session.context.phase == TurnPhase.Attack &&
            attacker.ownerId == session.memory.playerId &&
            defender.ownerId != session.memory.playerId &&
            target.defenderCountry in adjacentCountryIds &&
            attacker.troopCount > 1
    }
}

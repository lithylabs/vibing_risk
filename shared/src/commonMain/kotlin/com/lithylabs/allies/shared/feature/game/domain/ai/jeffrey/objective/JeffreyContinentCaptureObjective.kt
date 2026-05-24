package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

class JeffreyContinentCaptureObjective(
    private val plan: JeffreyContinentCapturePlan?,
    unavailableReason: String,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyContinentGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = plan?.let { plan ->
        "continent=${plan.continentId}, start=${plan.startCountry}, myTroops=${plan.startMyTroops}, opponentTroops=${plan.startOpponentTroops}, stopBelow=${plan.stopMyTroopCutoff}, needsCards=${plan.needsCards}"
    } ?: unavailableReason

    override fun commentReason(session: JeffreyAiSession): String =
        plan?.let { plan ->
            "start=${plan.startCountry}, steps=${plan.steps.size}, myTroops=${currentMyTroopsInside(session, plan)}, stopBelow=${plan.stopMyTroopCutoff}, needsCards=${plan.needsCards}"
        } ?: statusReason.orEmpty()

    override fun commentDecision(session: JeffreyAiSession): String? =
        nextAttackStep(session)?.let { step -> "${step.attackerCountry} -> ${step.defenderCountry}" }
            ?: plan?.startCountry

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus {
        val plan = plan ?: return AiObjectiveStatus.NoAction
        if (allContinentCountriesOwned(session, plan)) {
            statusReason = "continent captured"
            return AiObjectiveStatus.Success
        }
        val myTroops = currentMyTroopsInside(session, plan)
        if (myTroops < plan.stopMyTroopCutoff) {
            statusReason = "continent capture stopped, myTroops=$myTroops below ${plan.stopMyTroopCutoff}"
            return AiObjectiveStatus.NoAction
        }
        return when (session.context.phase) {
            TurnPhase.Draft -> when {
                session.context.draftTroopsRemaining > 0 && canDraft(session, plan) -> AiObjectiveStatus.Active
                plan.needsCards && session.context.cardResourceGain > 0 -> {
                    statusReason = "needs card trade"
                    AiObjectiveStatus.NoAction
                }
                session.context.draftTroopsRemaining <= 0 -> {
                    statusReason = "draft complete"
                    AiObjectiveStatus.Success
                }
                else -> AiObjectiveStatus.NoAction
            }
            TurnPhase.Attack ->
                if (nextAttackStep(session) != null) {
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
        val plan = plan ?: return null
        if (isBelowStopCutoff(session, plan)) {
            return null
        }
        val draftTroops = session.context.draftTroopsRemaining
        return if (draftTroops > 0 && canDraft(session, plan)) {
            GameAction.AdjustDraftTroops(
                actionIndex = session.context.nextActionIndex,
                country = plan.startCountry,
                numberTroops = draftTroops,
                playerId = session.memory.playerId,
            )
        } else {
            null
        }
    }

    override fun createAttackAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val plan = plan ?: return null
        if (isBelowStopCutoff(session, plan)) {
            return null
        }
        val step = nextAttackStep(session) ?: return null
        return GameAction.AttackCountry(
            actionIndex = session.context.nextActionIndex,
            attackerCountry = step.attackerCountry,
            defenderCountry = step.defenderCountry,
            playerId = session.memory.playerId,
        )
    }

    private fun canDraft(
        session: JeffreyAiSession,
        plan: JeffreyContinentCapturePlan,
    ): Boolean {
        val startCountry = session.context.countryStates[plan.startCountry] ?: return false
        return session.context.phase == TurnPhase.Draft &&
            startCountry.ownerId == session.memory.playerId
    }

    private fun isBelowStopCutoff(
        session: JeffreyAiSession,
        plan: JeffreyContinentCapturePlan,
    ): Boolean =
        currentMyTroopsInside(session, plan) < plan.stopMyTroopCutoff

    private fun nextAttackStep(session: JeffreyAiSession): JeffreyContinentCaptureStep? {
        val plan = plan ?: return null
        if (session.context.phase != TurnPhase.Attack) {
            return null
        }
        return plan.steps.firstOrNull { step ->
            val attacker = session.context.countryStates[step.attackerCountry] ?: return@firstOrNull false
            val defender = session.context.countryStates[step.defenderCountry] ?: return@firstOrNull false
            attacker.ownerId == session.memory.playerId &&
                defender.ownerId != session.memory.playerId &&
                attacker.troopCount >= defender.troopCount * CAPTURE_ATTACK_TROOP_MULTIPLIER
        }
    }

    private fun allContinentCountriesOwned(
        session: JeffreyAiSession,
        plan: JeffreyContinentCapturePlan,
    ): Boolean =
        plan.continentCountryIds.all { countryId ->
            session.context.countryStates[countryId]?.ownerId == session.memory.playerId
        }

    private fun currentMyTroopsInside(
        session: JeffreyAiSession,
        plan: JeffreyContinentCapturePlan,
    ): Int =
        plan.continentCountryIds.sumOf { countryId ->
            val country = session.context.countryStates[countryId] ?: return@sumOf 0
            if (country.ownerId == session.memory.playerId) country.troopCount else 0
        }

    private companion object {
        const val CAPTURE_ATTACK_TROOP_MULTIPLIER = 3
    }
}

data class JeffreyContinentCapturePlan(
    val continentId: String,
    val continentCountryIds: Set<String>,
    val startCountry: String,
    val steps: List<JeffreyContinentCaptureStep>,
    val startMyTroops: Int,
    val startOpponentTroops: Int,
    val stopMyTroopCutoff: Double,
    val needsCards: Boolean = false,
)

data class JeffreyContinentCaptureStep(
    val attackerCountry: String,
    val defenderCountry: String,
)

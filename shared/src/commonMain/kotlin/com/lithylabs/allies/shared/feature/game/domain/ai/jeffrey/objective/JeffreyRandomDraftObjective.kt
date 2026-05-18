package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.math.*
import kotlin.random.*

/**
 * Objective to place draft troops randomly across a set of candidate countries.
 */
class JeffreyRandomDraftObjective(
    val totalTroops: Int,
    val candidateCountries: List<String>,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyDraftRandomlyGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = null
    override val commentName: String = "RandomDraft"

    override fun commentReason(session: JeffreyAiSession): String =
        "fallback draft objective, placed=$troopsPlaced/$totalTroops"

    private val maxTroopsPerCountry: Int
    private var troopsPlaced: Int = 0
    private val draftedTroopsByCountry: MutableMap<String, Int> = mutableMapOf()

    init {
        require(totalTroops > 0) { "RandomDraftObjective requires at least one troop." }
        require(candidateCountries.isNotEmpty()) { "RandomDraftObjective requires at least one candidate country." }

        maxTroopsPerCountry = max(
            MIN_TROOPS_PER_COUNTRY,
            ceil((totalTroops.toDouble() / candidateCountries.size) * TROOP_VARIANCE_MULTIPLIER).toInt(),
        )
    }

    override fun getPhaseStrength(session: JeffreyAiSession): Int {
        val context = session.context
        return if (
            status == AiObjectiveStatus.Active &&
            context.phase == TurnPhase.Draft &&
            context.draftTroopsRemaining > 0 &&
            troopsPlaced < totalTroops &&
            availableCandidates(session).isNotEmpty()
        ) {
            0
        } else {
            -1
        }
    }

    override fun evaluate(
        session: JeffreyAiSession,
        lastAction: GameAction,
    ): AiObjectiveEvaluation =
        if (status == AiObjectiveStatus.Active && getPhaseStrength(session) < 0) {
            AiObjectiveEvaluation(AiObjectiveStatus.Success, "random draft objective no longer has draft work")
        } else {
            AiObjectiveEvaluation(status, statusReason)
        }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction {
        val context = session.context
        val country = availableCandidates(session).random(random)
        draftedTroopsByCountry[country] = (draftedTroopsByCountry[country] ?: 0) + 1
        troopsPlaced += 1

        return GameAction.AdjustDraftTroops(
            actionIndex = context.nextActionIndex,
            country = country,
            numberTroops = 1,
            playerId = session.memory.playerId,
        )
    }

    /**
     * Returns countries that are still valid targets under this objective.
     */
    private fun availableCandidates(session: JeffreyAiSession): List<String> {
        val ownedCountries = session.context.ownedCountriesByPlayer[session.memory.playerId].orEmpty()
        return candidateCountries
            .filter { country -> country in ownedCountries }
            .filter { country -> (draftedTroopsByCountry[country] ?: 0) < maxTroopsPerCountry }
    }

    private companion object {
        const val MIN_TROOPS_PER_COUNTRY = 3
        const val TROOP_VARIANCE_MULTIPLIER = 1.2
    }
}

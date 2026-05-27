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
    private val unavailableReason: String? = null,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyDraftRandomlyGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = unavailableReason

    override fun commentReason(session: JeffreyAiSession): String =
        if (canDraft(session)) {
            "fallback draft objective, placed=$troopsPlaced, remaining=${session.context.draftTroopsRemaining}"
        } else {
            unavailableReason.orEmpty()
        }

    override fun commentDecision(session: JeffreyAiSession): String? =
        candidateCountries.takeIf { countries -> countries.isNotEmpty() }?.joinToString(",")

    private val maxTroopsPerCountry: Int
    private var troopsPlaced: Int = 0
    private val draftedTroopsByCountry: MutableMap<String, Int> = mutableMapOf()

    init {
        maxTroopsPerCountry = max(
            MIN_TROOPS_PER_COUNTRY,
            if (candidateCountries.isEmpty()) {
                MIN_TROOPS_PER_COUNTRY
            } else {
                ceil((totalTroops.toDouble() / candidateCountries.size) * TROOP_VARIANCE_MULTIPLIER).toInt()
            },
        )
    }

    private fun canDraft(session: JeffreyAiSession): Boolean {
        val context = session.context
        val canDraft = context.phase == TurnPhase.Draft &&
                context.draftTroopsRemaining > 0 &&
                availableCandidates(session).isNotEmpty()
        return canDraft
    }

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus =
        when {
            canDraft(session) -> AiObjectiveStatus.Active
            session.context.phase == TurnPhase.Draft -> {
                statusReason = "random draft objective no longer has draft work"
                AiObjectiveStatus.Success
            }
            else -> AiObjectiveStatus.NoAction
        }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        if (!canDraft(session)) {
            return null
        }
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
        val cappedCandidates = candidateCountries
            .filter { country -> country in ownedCountries }
            .filter { country -> (draftedTroopsByCountry[country] ?: 0) < maxTroopsPerCountry }
        return cappedCandidates.ifEmpty {
            candidateCountries.filter { country -> country in ownedCountries }
        }
    }

    private companion object {
        const val MIN_TROOPS_PER_COUNTRY = 3
        const val TROOP_VARIANCE_MULTIPLIER = 1.2
    }
}

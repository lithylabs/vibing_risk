package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

class JeffreyContinentDraftObjective(
    private val claim: JeffreyContinentClaim?,
    noClaimReason: String? = null,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyContinentGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = claim?.let { selectedClaim ->
        "selectedContinent=${selectedClaim.continentId}"
    } ?: noClaimReason

    override fun commentReason(session: JeffreyAiSession): String =
        selectedDraftCountry(session)?.let { country ->
            "continent=${claim?.continentId}, country=${country.countryId}, troops=${country.troopCount}, drafting=${session.context.draftTroopsRemaining}"
        } ?: statusReason.orEmpty()

    override fun commentDecision(session: JeffreyAiSession): String? =
        selectedDraftCountry(session)?.countryId

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus =
        when {
            session.context.phase != TurnPhase.Draft -> {
                statusReason = "not in draft phase"
                AiObjectiveStatus.NoAction
            }
            session.context.draftTroopsRemaining <= 0 -> {
                statusReason = "draft complete"
                AiObjectiveStatus.Success
            }
            claim == null -> {
                statusReason = "no continent claim above 50"
                AiObjectiveStatus.NoAction
            }
            selectedDraftCountry(session) == null -> {
                statusReason = "no owned country in selected continent"
                AiObjectiveStatus.NoAction
            }
            else -> AiObjectiveStatus.Active
        }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val country = selectedDraftCountry(session) ?: return null
        val draftTroops = session.context.draftTroopsRemaining
        return if (
            session.context.phase == TurnPhase.Draft &&
            draftTroops > 0
        ) {
            GameAction.AdjustDraftTroops(
                actionIndex = session.context.nextActionIndex,
                country = country.countryId,
                numberTroops = draftTroops,
                playerId = session.memory.playerId,
            )
        } else {
            null
        }
    }

    private fun selectedDraftCountry(session: JeffreyAiSession): ContinentDraftCountry? {
        if (claim == null) {
            return null
        }
        return session.context.pickedContinentCountryIds
            .mapNotNull { countryId ->
                val country = session.context.countryStates[countryId] ?: return@mapNotNull null
                if (country.ownerId == session.memory.playerId) {
                    ContinentDraftCountry(
                        countryId = countryId,
                        troopCount = country.troopCount,
                    )
                } else {
                    null
                }
            }
            .maxWithOrNull(
                compareBy<ContinentDraftCountry> { country -> country.troopCount }
                    .thenByDescending { country -> country.countryId }
            )
    }

    private data class ContinentDraftCountry(
        val countryId: String,
        val troopCount: Int,
    )
}

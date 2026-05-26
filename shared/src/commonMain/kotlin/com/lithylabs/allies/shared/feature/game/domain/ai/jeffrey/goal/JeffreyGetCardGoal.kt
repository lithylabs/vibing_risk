package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Last-resort goal to earn a card by attacking at 50%+ odds or preparing the best future card attack.
 */
data object JeffreyGetCardGoal : AiAnalyzer<JeffreyAiSession>, AiGoal<JeffreyAiSession> {
    override fun analyze(
        session: JeffreyAiSession,
        gameState: GameState,
        action: GameAction?,
        mapConfig: MapConfig,
    ) {
        session.context.desiredFortify = desiredFortify(session)
    }

    override fun createObjectives(session: JeffreyAiSession): List<AiObjective<JeffreyAiSession>> =
        listOf(
            JeffreyGetCardObjective(
                attackTargets = JeffreyGetCardTargets.attackTargets(session),
                draftTargets = JeffreyGetCardTargets.draftTargets(session),
                noTargetReason = noTargetReason(session),
            )
        )

    private fun noTargetReason(session: JeffreyAiSession): String =
        if (session.context.playerConquered) {
            "card already captured this turn"
        } else if (session.context.legalAttacks.isEmpty()) {
            "no legal card attack"
        } else {
            "no card attack can reach required odds"
        }

    private fun desiredFortify(session: JeffreyAiSession): JeffreyDesiredFortify? {
        if (session.context.playerConquered) {
            return null
        }
        if (JeffreyGetCardTargets.attackTargets(session).isNotEmpty()) {
            return null
        }
        if (JeffreyGetCardTargets.draftTargets(session).isNotEmpty()) {
            return null
        }
        return session.context.legalAttacks
            .mapNotNull { attack -> desiredFortifyCandidate(session, attack) }
            .maxWithOrNull(
                compareBy<DesiredFortifyCandidate> { candidate -> candidate.resultProbability }
                    .thenBy { candidate -> candidate.currentProbability }
                    .thenByDescending { candidate -> candidate.movableTroops }
                    .thenByDescending { candidate -> -candidate.defenderTroops }
                    .thenByDescending { candidate -> candidate.attackerCountry }
                    .thenByDescending { candidate -> candidate.defenderCountry }
            )
            ?.let { candidate ->
                JeffreyDesiredFortify(
                    sourceCountryId = candidate.sourceCountry,
                    targetCountryId = candidate.attackerCountry,
                    desiredTroops = candidate.desiredTroops,
                    reason = "prepare card attack ${candidate.attackerCountry}->${candidate.defenderCountry}",
                )
            }
    }

    private fun desiredFortifyCandidate(
        session: JeffreyAiSession,
        attack: AiLegalAttack,
    ): DesiredFortifyCandidate? {
        val sources = connectedOwnedCountryIds(session, attack.attackerCountry)
            .filter { countryId -> countryId != attack.attackerCountry }
            .mapNotNull { countryId ->
                val country = session.context.countryStates[countryId] ?: return@mapNotNull null
                if (country.ownerId == session.memory.playerId && country.troopCount > 1) {
                    FortifySource(
                        countryId = countryId,
                        movableTroops = country.troopCount - 1,
                    )
                } else {
                    null
                }
            }
        val source = sources.maxWithOrNull(
            compareBy<FortifySource> { source -> source.movableTroops }
                .thenByDescending(FortifySource::countryId)
        ) ?: return null
        val troopsFor80 = JeffreyGetCardTargets.attackerTroopsForProbability(
            defenderTroops = attack.defenderTroops,
            targetProbability = JeffreyGetCardTargets.TARGET_DRAFT_WIN_PROBABILITY,
        )
        val troopsNeeded = (troopsFor80 - attack.attackerTroops).coerceAtLeast(1)
        val desiredTroops = minOf(source.movableTroops, troopsNeeded)
        val resultTroops = attack.attackerTroops + desiredTroops
        return DesiredFortifyCandidate(
            sourceCountry = source.countryId,
            attackerCountry = attack.attackerCountry,
            defenderCountry = attack.defenderCountry,
            defenderTroops = attack.defenderTroops,
            movableTroops = source.movableTroops,
            desiredTroops = desiredTroops,
            currentProbability = JeffreyGetCardTargets.winProbability(
                attackerTroops = attack.attackerTroops,
                defenderTroops = attack.defenderTroops,
            ),
            resultProbability = JeffreyGetCardTargets.winProbability(
                attackerTroops = resultTroops,
                defenderTroops = attack.defenderTroops,
            ),
        )
    }

    private fun connectedOwnedCountryIds(
        session: JeffreyAiSession,
        sourceCountry: String,
    ): Set<String> {
        val ownerId = session.context.countryStates[sourceCountry]?.ownerId ?: return emptySet()
        val visited = mutableSetOf<String>()
        val pending = ArrayDeque<String>()
        pending.add(sourceCountry)
        while (pending.isNotEmpty()) {
            val countryId = pending.removeFirst()
            if (!visited.add(countryId)) {
                continue
            }
            session.context.adjacentCountryIdsByCountry[countryId].orEmpty()
                .filter { adjacentCountryId -> session.context.countryStates[adjacentCountryId]?.ownerId == ownerId }
                .filterNot { adjacentCountryId -> adjacentCountryId in visited }
                .forEach(pending::add)
        }
        return visited
    }

    private data class FortifySource(
        val countryId: String,
        val movableTroops: Int,
    )

    private data class DesiredFortifyCandidate(
        val sourceCountry: String,
        val attackerCountry: String,
        val defenderCountry: String,
        val defenderTroops: Int,
        val movableTroops: Int,
        val desiredTroops: Int,
        val currentProbability: Double,
        val resultProbability: Double,
    )
}

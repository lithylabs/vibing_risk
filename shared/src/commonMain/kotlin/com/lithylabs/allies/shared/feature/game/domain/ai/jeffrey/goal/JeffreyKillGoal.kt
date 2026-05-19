package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.math.*

/**
 * Goal skill for reasoning about paths that could eliminate another player.
 */
data object JeffreyKillGoal : AiAnalyzer<JeffreyAiSession>, AiGoal<JeffreyAiSession> {
    private val killPathCreator = KillPathCreator()

    override fun analyze(
        session: JeffreyAiSession,
        gameState: GameState,
        action: GameAction?,
        mapConfig: MapConfig,
    ) {
        val availableResourceGain = gameState.playerResourceGain + session.context.cardResourceGain
        val countriesForCompletion = affordableCountriesForCompletion(
            aiPlayerId = session.memory.playerId,
            ownedCountriesByPlayer = session.context.ownedCountriesByPlayer,
            countries = gameState.map,
            availableResourceGain = availableResourceGain,
        )
        session.context.killPathsByStartCountry.clear()
        if (countriesForCompletion.isEmpty()) {
            session.context.pickedKillCandidate = null
            session.context.pickedKillPath = null
            return
        }
        session.context.killPathsByStartCountry.putAll(
            killPathCreator.createPaths(
                startingCountries = session.context.ownedCountriesByPlayer[session.memory.playerId].orEmpty(),
                countriesForCompletion = countriesForCompletion,
                countries = gameState.map,
                mapConfig = mapConfig,
                blockedOwnerId = session.memory.playerId,
            ).mapValues { (_, paths) -> paths.toMutableList() }
        )
        session.context.pickedKillCandidate = pickedKillCandidate(
            gameState = gameState,
            availableResourceGain = availableResourceGain,
            countriesForCompletion = countriesForCompletion,
            killPathsByStartCountry = session.context.killPathsByStartCountry,
        )
        session.context.pickedKillPath = session.context.pickedKillCandidate
            ?.paths
            ?.singleOrNull()
    }

    override fun createObjectives(session: JeffreyAiSession): List<AiObjective<JeffreyAiSession>> =
        listOf(
            JeffreyKillPlayerObjective(
                candidate = session.context.pickedKillCandidate,
                reason = killObjectiveReason(session),
            )
        )

    private fun killObjectiveReason(session: JeffreyAiSession): String =
        session.context.pickedKillCandidate?.let { candidate ->
            "candidate=${candidate.killedPlayerId}, totalCost=${candidate.totalCost}, paths=${candidate.paths.size}"
        } ?: if (session.context.killPathsByStartCountry.isEmpty()) {
            "no affordable kill paths"
        } else {
            "no kill candidate selected"
        }

    /**
     * Returns the countries required to eliminate each opponent.
     */
    private fun countriesForCompletion(
        aiPlayerId: String,
        ownedCountriesByPlayer: Map<String, List<String>>,
    ): Map<String, Set<String>> =
        ownedCountriesByPlayer
            .filterKeys { playerId -> playerId != aiPlayerId }
            .filterValues { countryIds -> countryIds.isNotEmpty() }
            .mapValues { (_, countryIds) -> countryIds.toSet() }

    /**
     * Filters out targets that cannot be killed even under the optimistic lower bound.
     *
     * Full path generation is expensive on the real map. This bound intentionally ignores route
     * cost and assumes every AI troop can contribute, so skipping here cannot discard an actually
     * affordable kill candidate.
     */
    private fun affordableCountriesForCompletion(
        aiPlayerId: String,
        ownedCountriesByPlayer: Map<String, List<String>>,
        countries: Map<String, CountryState>,
        availableResourceGain: Int,
    ): Map<String, Set<String>> {
        val aiTroops = ownedCountriesByPlayer[aiPlayerId].orEmpty()
            .sumOf { countryId -> countries[countryId]?.troopCount ?: 0 }
        return countriesForCompletion(
            aiPlayerId = aiPlayerId,
            ownedCountriesByPlayer = ownedCountriesByPlayer,
        ).filterValues { countryIds ->
            optimisticResourceDeficit(
                targetCountryIds = countryIds,
                countries = countries,
                aiTroops = aiTroops,
            ) <= availableResourceGain
        }
    }

    private fun optimisticResourceDeficit(
        targetCountryIds: Set<String>,
        countries: Map<String, CountryState>,
        aiTroops: Int,
    ): Int {
        val minimumKillCost = targetCountryIds.sumOf { countryId ->
            countries[countryId]?.attackCost ?: 0
        }
        val requiredTroops = ceil(minimumKillCost * KILL_COST_SAFETY_MULTIPLIER).toInt()
        return (requiredTroops - aiTroops).coerceAtLeast(0)
    }

    /**
     * Chooses the cheapest kill candidate that has enough available troops to be worth pursuing.
     */
    private fun pickedKillCandidate(
        gameState: GameState,
        availableResourceGain: Int,
        countriesForCompletion: Map<String, Set<String>>,
        killPathsByStartCountry: Map<String, List<JeffreyKillPath>>,
    ): JeffreyKillCandidate? =
        killCandidates(
            countriesForCompletion = countriesForCompletion,
            killPathsByStartCountry = killPathsByStartCountry,
        )
            .filter { candidate ->
                resourceDeficit(
                    candidate = candidate,
                    gameState = gameState,
                ) <= availableResourceGain
            }
            .minByOrNull(JeffreyKillCandidate::totalCost)

    private fun killCandidates(
        countriesForCompletion: Map<String, Set<String>>,
        killPathsByStartCountry: Map<String, List<JeffreyKillPath>>,
    ): Sequence<JeffreyKillCandidate> = sequence {
        val paths = killPathsByStartCountry.values.flatten()
        countriesForCompletion.forEach { (playerId, countryIds) ->
            paths
                .filter { path -> playerId in path.killedPlayerIds }
                .forEach { path ->
                    yield(
                        JeffreyKillCandidate(
                            killedPlayerId = playerId,
                            paths = listOf(path),
                            totalCost = path.totalCost,
                            coveredCountryIds = countryIds,
                        )
                    )
                }

            paths
                .filter { path -> path.coveredCountryIds(countryIds).isNotEmpty() }
                .flatMapIndexed { firstIndex, firstPath ->
                    paths.drop(firstIndex + 1).map { secondPath -> firstPath to secondPath }
                }
                .filter { (firstPath, secondPath) -> firstPath.startCountryId != secondPath.startCountryId }
                .filter { (firstPath, secondPath) -> firstPath.attackedCountryIds().intersect(secondPath.attackedCountryIds()).isEmpty() }
                .mapNotNull { (firstPath, secondPath) ->
                    val coveredCountryIds = firstPath.coveredCountryIds(countryIds) +
                        secondPath.coveredCountryIds(countryIds)
                    if (coveredCountryIds == countryIds) {
                        JeffreyKillCandidate(
                            killedPlayerId = playerId,
                            paths = listOf(firstPath, secondPath),
                            totalCost = firstPath.totalCost + secondPath.totalCost,
                            coveredCountryIds = coveredCountryIds,
                        )
                    } else {
                        null
                    }
                }
                .forEach { candidate -> yield(candidate) }
        }
    }

    private fun resourceDeficit(
        candidate: JeffreyKillCandidate,
        gameState: GameState,
    ): Int =
        candidate.paths.sumOf { path ->
            val startTroops = gameState.map[path.startCountryId]?.troopCount ?: 0
            val requiredTroops = ceil(path.totalCost * KILL_COST_SAFETY_MULTIPLIER).toInt()
            (requiredTroops - startTroops).coerceAtLeast(0)
        }

    private fun JeffreyKillPath.coveredCountryIds(countryIds: Set<String>): Set<String> =
        attackedCountryIds().intersect(countryIds)

    private fun JeffreyKillPath.attackedCountryIds(): Set<String> =
        attackedCountries.map(AttackedCountry::countryId).toSet()

    private val CountryState.attackCost: Int
        get() = troopCount + CAPTURE_COST

    private const val KILL_COST_SAFETY_MULTIPLIER = 1.25
    private const val CAPTURE_COST = 1
}

class JeffreyKillPlayerObjective(
    private val candidate: JeffreyKillCandidate?,
    reason: String,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyKillGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = reason

    override fun commentReason(session: JeffreyAiSession): String =
        candidate?.let { candidate ->
            "totalCost=${candidate.totalCost}, paths=${candidate.paths.size}"
        } ?: statusReason.orEmpty()

    override fun commentDecision(session: JeffreyAiSession): String? =
        candidate?.killedPlayerId

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus =
        AiObjectiveStatus.NoAction
}

package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.math.*

/**
 * Goal skill for reasoning about a single path that could eliminate another player.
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
        val reserveTroops = reserveTroops(
            gameState = gameState,
            cardResourceGain = session.context.cardResourceGain,
        )
        val countriesForCompletion = countriesForCompletion(
            aiPlayerId = session.memory.playerId,
            ownedCountriesByPlayer = session.context.ownedCountriesByPlayer,
        )
        session.context.killPathsByStartCountry.clear()
        if (countriesForCompletion.isEmpty()) {
            session.context.pickedKillCandidate = null
            session.context.pickedKillPath = null
            return
        }

        val candidates = countriesForCompletion.mapNotNull { (playerId, countryIds) ->
            val startingCountryMaxCosts = startingCountryMaxCosts(
                startingCountries = session.context.ownedCountriesByPlayer[session.memory.playerId].orEmpty(),
                countries = gameState.map,
                availableResourceGain = availableResourceGain,
                reserveTroops = reserveTroops,
            )
            if (startingCountryMaxCosts.isEmpty()) {
                return@mapNotNull null
            }

            val pathsByStartCountry = killPathCreator.createPaths(
                startingCountryMaxCosts = startingCountryMaxCosts,
                targetPlayerId = playerId,
                targetCountryIds = countryIds,
                countries = gameState.map,
                mapConfig = mapConfig,
                blockedOwnerId = session.memory.playerId,
            )
            storeKillPaths(
                session = session,
                pathsByStartCountry = pathsByStartCountry,
            )
            pickedKillCandidate(
                playerId = playerId,
                countryIds = countryIds,
                pathsByStartCountry = pathsByStartCountry,
                gameState = gameState,
                availableResourceGain = availableResourceGain,
                reserveTroops = reserveTroops,
            )
        }

        session.context.pickedKillCandidate = candidates.minByOrNull(JeffreyKillCandidate::totalCost)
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

    private fun storeKillPaths(
        session: JeffreyAiSession,
        pathsByStartCountry: Map<String, List<JeffreyKillPath>>,
    ) {
        pathsByStartCountry.forEach { (startCountryId, paths) ->
            val storedPaths = session.context.killPathsByStartCountry.getOrPut(startCountryId) {
                mutableListOf()
            }
            storedPaths.addAll(paths)
        }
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

    private fun startingCountryMaxCosts(
        startingCountries: List<String>,
        countries: Map<String, CountryState>,
        availableResourceGain: Int,
        reserveTroops: Int,
    ): Map<String, Int> =
        startingCountries.mapNotNull { countryId ->
            val startTroops = countries[countryId]?.troopCount ?: return@mapNotNull null
            val availableTroops = startTroops + availableResourceGain
            val maxCost = maxKillPathCost(
                availableTroops = availableTroops,
                reserveTroops = reserveTroops,
            )
            if (maxCost > 0) {
                countryId to maxCost
            } else {
                null
            }
        }.toMap()

    /**
     * Chooses the cheapest single-path kill candidate that preserves the card-trade reserve.
     */
    private fun pickedKillCandidate(
        playerId: String,
        countryIds: Set<String>,
        pathsByStartCountry: Map<String, List<JeffreyKillPath>>,
        gameState: GameState,
        availableResourceGain: Int,
        reserveTroops: Int,
    ): JeffreyKillCandidate? {
        val paths = pathsByStartCountry.values
            .flatten()
        val coveredCountryIds = paths
            .flatMap(JeffreyKillPath::attackedCountries)
            .map(AttackedCountry::countryId)
            .filterTo(mutableSetOf()) { countryId -> countryId in countryIds }
        if (!coveredCountryIds.containsAll(countryIds)) {
            return null
        }
        if (
            paths.any { killPath ->
                !hasReserveAfterKill(
                    path = killPath,
                    gameState = gameState,
                    availableResourceGain = availableResourceGain,
                    reserveTroops = reserveTroops,
                )
            }
        ) {
            return null
        }

        return JeffreyKillCandidate(
            killedPlayerId = playerId,
            paths = paths,
            totalCost = paths.sumOf(JeffreyKillPath::totalCost),
            coveredCountryIds = countryIds,
        )
    }

    private fun hasReserveAfterKill(
        path: JeffreyKillPath,
        gameState: GameState,
        availableResourceGain: Int,
        reserveTroops: Int,
    ): Boolean {
        val startTroops = gameState.map[path.startCountryId]?.troopCount ?: 0
        val availableTroops = startTroops + availableResourceGain
        val requiredTroops = bufferedKillCost(path.totalCost)
        return availableTroops - requiredTroops > reserveTroops
    }

    private fun maxKillPathCost(
        availableTroops: Int,
        reserveTroops: Int,
    ): Int {
        val spendableTroops = availableTroops - reserveTroops - MINIMUM_RESERVE_MARGIN
        if (spendableTroops <= 0) {
            return 0
        }
        return floor(spendableTroops / KILL_COST_SAFETY_MULTIPLIER).toInt()
    }

    private fun bufferedKillCost(pathCost: Int): Int =
        ceil(pathCost * KILL_COST_SAFETY_MULTIPLIER).toInt()

    private fun reserveTroops(
        gameState: GameState,
        cardResourceGain: Int,
    ): Int =
        if (cardResourceGain > 0) {
            GameLogic.nextTradeBonusAfter(gameState.nextCardTradeBonus)
        } else {
            gameState.nextCardTradeBonus
        }

    private const val KILL_COST_SAFETY_MULTIPLIER = 1.25
    private const val MINIMUM_RESERVE_MARGIN = 1
}

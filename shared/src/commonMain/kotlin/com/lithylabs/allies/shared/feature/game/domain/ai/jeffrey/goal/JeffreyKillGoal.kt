package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Goal skill for reasoning about paths that could eliminate another player.
 */
data object JeffreyKillGoal : AiAnalyzer<JeffreyAiSession>, AiGoal<JeffreyAiSession> {
    override fun analyze(
        session: JeffreyAiSession,
        step: GameStep,
        mapConfig: MapConfig,
    ) {
        val gameState = step.gameState
        session.context.killPathsByStartCountry.clear()
        session.context.killPathsByStartCountry.putAll(
            killPathsByStartCountry(
                gameState = gameState,
                mapConfig = mapConfig,
                aiPlayerId = session.memory.playerId,
                ownedCountriesByPlayer = session.context.ownedCountriesByPlayer,
            ).mapValues { (_, paths) -> paths.toMutableList() }
        )
        session.context.pickedKillPath = pickedKillPath(
            gameState = gameState,
            availableResourceGain = gameState.playerResourceGain + session.context.cardResourceGain,
            killPathsByStartCountry = session.context.killPathsByStartCountry,
        )
    }

    override fun createPlan(session: JeffreyAiSession): AiPlan<JeffreyAiSession>? = null

    /**
     * Grows kill paths from each owned country until every opponent has a kill path or the path dead-ends.
     */
    private fun killPathsByStartCountry(
        gameState: GameState,
        mapConfig: MapConfig,
        aiPlayerId: Int,
        ownedCountriesByPlayer: Map<Int, List<String>>,
    ): Map<String, List<JeffreyKillPath>> {
        val targetCountryIdsByPlayer = ownedCountriesByPlayer
            .filterKeys { playerId -> playerId != aiPlayerId }
            .filterValues { countryIds -> countryIds.isNotEmpty() }
            .mapValues { (_, countryIds) -> countryIds.toSet() }
        val aiCountryIds = ownedCountriesByPlayer[aiPlayerId].orEmpty()

        return aiCountryIds.associateWith { startCountryId ->
            killPathsForStartCountry(
                gameState = gameState,
                mapConfig = mapConfig,
                aiPlayerId = aiPlayerId,
                startCountryId = startCountryId,
                targetCountryIdsByPlayer = targetCountryIdsByPlayer,
            )
        }
    }

    /**
     * Returns the paths created while searching from one owned country.
     */
    private fun killPathsForStartCountry(
        gameState: GameState,
        mapConfig: MapConfig,
        aiPlayerId: Int,
        startCountryId: String,
        targetCountryIdsByPlayer: Map<Int, Set<String>>,
    ): List<JeffreyKillPath> {
        val openPaths = initialPaths(
            gameState = gameState,
            mapConfig = mapConfig,
            aiPlayerId = aiPlayerId,
            startCountryId = startCountryId,
        ).toMutableList()
        val createdPaths = openPaths.toMutableList()
        val killedPlayerIds = mutableSetOf<Int>()
        val bestCostByState = openPaths.associate { path -> path.stateKey() to path.totalCost }
            .toMutableMap()

        while (openPaths.isNotEmpty() && killedPlayerIds.size < targetCountryIdsByPlayer.size) {
            val path = openPaths.removeCheapest()
            val newKilledPlayerId = path.firstNewKilledPlayerId(
                targetCountryIdsByPlayer = targetCountryIdsByPlayer,
                killedPlayerIds = killedPlayerIds,
            )
            if (newKilledPlayerId != null) {
                path.markKilledPlayer(newKilledPlayerId)
                killedPlayerIds.add(newKilledPlayerId)
                if (killedPlayerIds.size == targetCountryIdsByPlayer.size) {
                    break
                }
            }

            expandedPaths(
                path = path,
                gameState = gameState,
                mapConfig = mapConfig,
                aiPlayerId = aiPlayerId,
            ).forEach { expandedPath ->
                val stateKey = expandedPath.stateKey()
                val previousBestCost = bestCostByState[stateKey]
                if (previousBestCost == null || expandedPath.totalCost < previousBestCost) {
                    bestCostByState[stateKey] = expandedPath.totalCost
                    openPaths.add(expandedPath)
                    createdPaths.add(expandedPath)
                }
            }
        }

        return createdPaths
    }

    /**
     * Chooses the cheapest kill path that has enough available troops to be worth pursuing.
     */
    private fun pickedKillPath(
        gameState: GameState,
        availableResourceGain: Int,
        killPathsByStartCountry: Map<String, List<JeffreyKillPath>>,
    ): JeffreyKillPath? {
        return killPathsByStartCountry
            .values
            .asSequence()
            .flatten()
            .filter { path -> path.killedPlayerIds.isNotEmpty() }
            .filter { path ->
                val countryTroops = gameState.map[path.startCountryId]?.troopCount ?: 0
                (path.totalCost * KILL_COST_SAFETY_MULTIPLIER) < (countryTroops + availableResourceGain)
            }
            .minByOrNull { path -> path.totalCost }
    }

    /**
     * Creates one-step paths from [startCountryId] into countries Jeffrey does not own.
     */
    private fun initialPaths(
        gameState: GameState,
        mapConfig: MapConfig,
        aiPlayerId: Int,
        startCountryId: String,
    ): List<JeffreyKillPath> =
        MapLogic.adjacentCountryIds(mapConfig, startCountryId)
            .mapNotNull { attackedCountryId ->
                val attackedCountry = gameState.map[attackedCountryId] ?: return@mapNotNull null
                if (attackedCountry.ownerId == aiPlayerId) {
                    return@mapNotNull null
                }

                JeffreyKillPath(
                    startCountryId = startCountryId,
                    previousPath = null,
                    attackedCountry = attackedCountry.toAttackedCountry(
                        countryId = attackedCountryId,
                        aggregateCost = attackedCountry.attackCost,
                    ),
                )
            }

    /**
     * Adds every unvisited adjacent country that Jeffrey does not own.
     */
    private fun expandedPaths(
        path: JeffreyKillPath,
        gameState: GameState,
        mapConfig: MapConfig,
        aiPlayerId: Int,
    ): List<JeffreyKillPath> {
        return MapLogic.adjacentCountryIds(mapConfig, path.currentCountryId)
            .mapNotNull { nextCountryId ->
                val nextCountry = gameState.map[nextCountryId] ?: return@mapNotNull null
                if (nextCountry.ownerId == aiPlayerId || path.hasAttacked(nextCountryId)) {
                    return@mapNotNull null
                }

                val aggregateCost = path.totalCost + nextCountry.attackCost
                JeffreyKillPath(
                    startCountryId = path.startCountryId,
                    previousPath = path,
                    attackedCountry = nextCountry.toAttackedCountry(
                        countryId = nextCountryId,
                        aggregateCost = aggregateCost,
                    ),
                )
            }
    }

    private fun MutableList<JeffreyKillPath>.removeCheapest(): JeffreyKillPath {
        val cheapestIndex = indices.minBy { index -> this[index].totalCost }
        return removeAt(cheapestIndex)
    }

    private fun JeffreyKillPath.firstNewKilledPlayerId(
        targetCountryIdsByPlayer: Map<Int, Set<String>>,
        killedPlayerIds: Set<Int>,
    ): Int? =
        targetCountryIdsByPlayer
            .filterKeys { playerId -> playerId !in killedPlayerIds }
            .entries
            .firstOrNull { (_, targetCountryIds) -> kills(targetCountryIds) }
            ?.key

    private fun JeffreyKillPath.kills(targetCountryIds: Set<String>): Boolean =
        targetCountryIds.all { countryId -> hasAttacked(countryId) }

    private fun JeffreyKillPath.stateKey(): String =
        "$startCountryId|$currentCountryId|$attackedCountryIdsKey"

    private fun CountryState.toAttackedCountry(
        countryId: String,
        aggregateCost: Int,
    ): AttackedCountry =
        AttackedCountry(
            countryId = countryId,
            cost = attackCost,
            aggregateCost = aggregateCost,
        )

    private val CountryState.attackCost: Int
        get() = troopCount + CAPTURE_COST

    private const val CAPTURE_COST = 1
    private const val KILL_COST_SAFETY_MULTIPLIER = 1.25
}

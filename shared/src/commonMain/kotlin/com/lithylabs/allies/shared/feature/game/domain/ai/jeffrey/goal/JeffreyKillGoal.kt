package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Goal skill for reasoning about paths that could eliminate another player.
 */
data object JeffreyKillGoal : AiAnalyzer<JeffreyAiSession>, AiGoal<JeffreyAiSession> {
    private val killPathCreator = KillPathCreator()

    override fun analyze(
        session: JeffreyAiSession,
        step: GameStep,
        mapConfig: MapConfig,
    ) {
        val gameState = step.gameState
        session.context.killPathsByStartCountry.clear()
        session.context.killPathsByStartCountry.putAll(
            killPathCreator.createPaths(
                startingCountries = session.context.ownedCountriesByPlayer[session.memory.playerId].orEmpty(),
                countriesForCompletion = countriesForCompletion(
                    aiPlayerId = session.memory.playerId,
                    ownedCountriesByPlayer = session.context.ownedCountriesByPlayer,
                ),
                countries = gameState.map,
                mapConfig = mapConfig,
                blockedOwnerId = session.memory.playerId,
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

    private const val KILL_COST_SAFETY_MULTIPLIER = 1.25
}

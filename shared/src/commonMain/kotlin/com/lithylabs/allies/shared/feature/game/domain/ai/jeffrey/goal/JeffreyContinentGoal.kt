package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.math.*

/**
 * Goal skill for reasoning about continent claims.
 */
data object JeffreyContinentGoal : AiAnalyzer<JeffreyAiSession>, AiGoal<JeffreyAiSession> {
    override fun analyze(
        session: JeffreyAiSession,
        step: GameStep,
        mapConfig: MapConfig,
    ) {
        val gameState = step.gameState
        val claims = continentClaims(
            gameState = gameState,
            mapConfig = mapConfig,
        ).filter { claim -> claim.strength > MIN_CLAIM_STRENGTH }

        session.context.continentClaims.clear()
        session.context.continentClaims.addAll(claims)
        session.context.pickedContinentClaim = claims
            .filter { claim -> claim.playerId == session.memory.playerId }
            .maxByOrNull { claim -> claim.strength }
    }

    override fun createPlan(session: JeffreyAiSession): AiPlan<JeffreyAiSession>? = null

    /**
     * Builds continent claims for players with enough presence to matter.
     */
    private fun continentClaims(
        gameState: GameState,
        mapConfig: MapConfig,
    ): List<JeffreyContinentClaim> =
        mapConfig.continents.flatMap { continent ->
            val nearbyCountryIds = nearbyCountryIds(
                mapConfig = mapConfig,
                continentCountryIds = continent.countryIds.toSet(),
            )
            val playerTroops = gameState.players.associate { player ->
                val insideTroops = continent.countryIds.sumOf { countryId ->
                    gameState.map[countryId]?.troopsFor(player.id) ?: 0
                }
                val nearbyTroops = nearbyCountryIds.sumOf { countryId ->
                    gameState.map[countryId]?.troopsFor(player.id) ?: 0
                }

                player.id to ClaimTroops(
                    insideTroops = insideTroops,
                    nearbyTroops = nearbyTroops,
                )
            }

            gameState.players.map { player ->
                val troops = playerTroops.getValue(player.id)
                JeffreyContinentClaim(
                    continentId = continent.id,
                    playerId = player.id,
                    insideTroops = troops.insideTroops,
                    nearbyTroops = troops.nearbyTroops,
                    strength = claimStrength(
                        playerId = player.id,
                        continent = continent,
                        countries = gameState.map,
                        playerTroops = playerTroops,
                    ),
                    isOwned = isOwned(
                        continent = continent,
                        countries = gameState.map,
                        playerId = player.id,
                    ),
                )
            }
        }

    /**
     * Finds countries one or two moves away from the continent border.
     */
    private fun nearbyCountryIds(
        mapConfig: MapConfig,
        continentCountryIds: Set<String>,
    ): Set<String> {
        val oneAway = continentCountryIds
            .flatMap { countryId -> MapLogic.adjacentCountryIds(mapConfig, countryId) }
            .filterNot { countryId -> countryId in continentCountryIds }
            .toSet()
        val twoAway = oneAway
            .flatMap { countryId -> MapLogic.adjacentCountryIds(mapConfig, countryId) }
            .filterNot { countryId -> countryId in continentCountryIds }
            .toSet()

        return oneAway + twoAway
    }

    /**
     * Converts continent presence into a 0-100 claim signal.
     */
    private fun claimStrength(
        playerId: Int,
        continent: ContinentConfig,
        countries: Map<String, CountryState>,
        playerTroops: Map<Int, ClaimTroops>,
    ): Int {
        if (isOwned(continent, countries, playerId)) {
            return OWNED_CLAIM_STRENGTH
        }

        val troops = playerTroops.getValue(playerId)
        if (troops.insideTroops == 0 && troops.nearbyTroops == 0) {
            return NO_CLAIM_STRENGTH
        }

        val claimTroops = troops.claimTroops
        val strongestOpponentClaimTroops = playerTroops
            .filterKeys { opponentId -> opponentId != playerId }
            .values
            .maxOfOrNull { opponentTroops -> opponentTroops.claimTroops }
            ?: 0.0

        val rawStrength = if (claimTroops == 0.0 && strongestOpponentClaimTroops == 0.0) {
            NO_CLAIM_STRENGTH
        } else {
            round((claimTroops / (claimTroops + strongestOpponentClaimTroops)) * 100).toInt()
        }

        return if (troops.insideTroops == 0) {
            min(rawStrength, NEARBY_ONLY_CLAIM_CAP)
        } else {
            min(rawStrength, UNOWNED_CLAIM_CAP)
        }
    }

    /**
     * Returns whether [playerId] owns every country in [continent].
     */
    private fun isOwned(
        continent: ContinentConfig,
        countries: Map<String, CountryState>,
        playerId: Int,
    ): Boolean =
        continent.countryIds.isNotEmpty() &&
            continent.countryIds.all { countryId -> countries[countryId]?.ownerId == playerId }

    private fun CountryState.troopsFor(playerId: Int): Int =
        if (ownerId == playerId) troopCount else 0

    private data class ClaimTroops(
        val insideTroops: Int,
        val nearbyTroops: Int,
    ) {
        val claimTroops: Double = insideTroops + (nearbyTroops * NEARBY_TROOP_WEIGHT)
    }

    private const val MIN_CLAIM_STRENGTH = 50
    private const val OWNED_CLAIM_STRENGTH = 100
    private const val UNOWNED_CLAIM_CAP = 99
    private const val NEARBY_ONLY_CLAIM_CAP = 49
    private const val NO_CLAIM_STRENGTH = 0
    private const val NEARBY_TROOP_WEIGHT = 0.5
}

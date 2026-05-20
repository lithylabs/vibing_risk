package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.math.*

/**
 * Goal skill for reasoning about continent claims.
 */
data object JeffreyContinentGoal : AiAnalyzer<JeffreyAiSession>, AiGoal<JeffreyAiSession> {
    override fun analyze(
        session: JeffreyAiSession,
        gameState: GameState,
        action: GameAction?,
        mapConfig: MapConfig,
    ) {
        val mapHelper = MapHelper(
            gameState = gameState,
            mapConfig = mapConfig,
        )
        val claims = continentClaims(
            gameState = gameState,
            mapConfig = mapConfig,
            mapHelper = mapHelper,
        ).filter { claim -> claim.strength > MIN_CLAIM_STRENGTH }

        session.context.continentClaims.clear()
        session.context.continentClaims.addAll(claims)
        val pickedClaim = claims
            .filter { claim -> claim.playerId == session.memory.playerId }
            .minWithOrNull(
                compareBy<JeffreyContinentClaim> { claim -> claim.troopsToConquer }
                    .thenByDescending { claim -> claim.strength }
            )
        session.context.pickedContinentClaim = pickedClaim
        session.context.pickedContinentCountryIds = pickedClaim
            ?.let { claim ->
                mapConfig.continents
                    .firstOrNull { continent -> continent.id == claim.continentId }
                    ?.countryIds
                    ?.toSet()
            }
            ?: emptySet()
    }

    override fun createObjectives(session: JeffreyAiSession): List<AiObjective<JeffreyAiSession>> =
        listOf(
            JeffreyContinentObjective(
                claim = session.context.pickedContinentClaim,
                noClaimReason = "no continent claim above 50",
            ),
            JeffreyContinentDraftObjective(
                claim = session.context.pickedContinentClaim,
                noClaimReason = "no continent claim above 50",
            ),
        )

    /**
     * Builds continent claims for players with enough presence to matter.
     */
    private fun continentClaims(
        gameState: GameState,
        mapConfig: MapConfig,
        mapHelper: MapHelper,
    ): List<JeffreyContinentClaim> =
        mapConfig.continents.flatMap { continent ->
            val nearbyCountryIds = mapHelper.countryIdsWithinDistance(
                countryIds = continent.countryIds.toSet(),
                distance = NEARBY_COUNTRY_DISTANCE,
            )
            val playerTroops = gameState.players.associate { player ->
                val insideTroops = mapHelper.troopCountOwnedByPlayer(
                    countryIds = continent.countryIds,
                    playerId = player.id,
                )
                val nearbyTroops = mapHelper.troopCountOwnedByPlayer(
                    countryIds = nearbyCountryIds,
                    playerId = player.id,
                )

                player.id to ClaimTroops(
                    insideTroops = insideTroops,
                    nearbyTroops = nearbyTroops,
                )
            }

            gameState.players.map { player ->
                val troops = playerTroops.getValue(player.id)
                val isOwned = mapHelper.areAllOwnedBy(
                    countryIds = continent.countryIds,
                    playerId = player.id,
                )
                JeffreyContinentClaim(
                    continentId = continent.id,
                    playerId = player.id,
                    insideTroops = troops.insideTroops,
                    nearbyTroops = troops.nearbyTroops,
                    strongestOpponentInsideTroops = strongestOpponentInsideTroops(
                        playerId = player.id,
                        playerTroops = playerTroops,
                    ),
                    troopsToConquer = troopsToConquer(
                        playerId = player.id,
                        continentCountryIds = continent.countryIds,
                        gameState = gameState,
                    ),
                    strength = claimStrength(
                        playerId = player.id,
                        isOwned = isOwned,
                        playerTroops = playerTroops,
                    ),
                    isOwned = isOwned,
                )
            }
        }

    /**
     * Converts continent presence into a 0-100 claim signal.
     */
    private fun claimStrength(
        playerId: String,
        isOwned: Boolean,
        playerTroops: Map<String, ClaimTroops>,
    ): Int {
        if (isOwned) {
            return OWNED_CLAIM_STRENGTH
        }

        val troops = playerTroops.getValue(playerId)
        if (troops.insideTroops == 0 && troops.nearbyTroops == 0) {
            return NO_CLAIM_STRENGTH
        }

        val claimTroops = troops.claimTroops
        val strongestOpponentInsideTroops = strongestOpponentInsideTroops(
            playerId = playerId,
            playerTroops = playerTroops,
        ).toDouble()

        val rawStrength = if (claimTroops == 0.0 && strongestOpponentInsideTroops == 0.0) {
            NO_CLAIM_STRENGTH
        } else {
            round((claimTroops / (claimTroops + strongestOpponentInsideTroops)) * 100).toInt()
        }

        return if (troops.insideTroops == 0) {
            min(rawStrength, NEARBY_ONLY_CLAIM_CAP)
        } else {
            min(rawStrength, UNOWNED_CLAIM_CAP)
        }
    }

    private fun strongestOpponentInsideTroops(
        playerId: String,
        playerTroops: Map<String, ClaimTroops>,
    ): Int =
        playerTroops
            .filterKeys { opponentId -> opponentId != playerId }
            .values
            .maxOfOrNull { opponentTroops -> opponentTroops.insideTroops }
            ?: 0

    private fun troopsToConquer(
        playerId: String,
        continentCountryIds: Iterable<String>,
        gameState: GameState,
    ): Int =
        continentCountryIds.sumOf { countryId ->
            val country = gameState.map[countryId] ?: return@sumOf 0
            if (country.ownerId == playerId) 0 else country.troopCount
        }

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
    private const val NEARBY_COUNTRY_DISTANCE = 2
}

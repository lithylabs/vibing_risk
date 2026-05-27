package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.math.*

/**
 * Goal skill for reasoning about continent claims.
 */
data object JeffreyContinentGoal : AiAnalyzer<JeffreyAiSession>, AiGoal<JeffreyAiSession> {
    private val attackForestBuilder = AttackForestBuilder()
    private val countryNetworkFinder = CountryNetworkFinder()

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
            JeffreyContinentCaptureObjective(
                plan = continentCapturePlan(session),
                unavailableReason = continentCaptureUnavailableReason(session),
            ),
            JeffreyContinentConsolidateObjective(
                target = continentConsolidateTarget(session),
                unavailableReason = continentConsolidateUnavailableReason(session),
            ),
            JeffreyContinentDraftObjective(
                claim = session.context.pickedContinentClaim,
                noClaimReason = "no continent claim above 50",
            ),
        )

    private fun continentCapturePlan(session: JeffreyAiSession): JeffreyContinentCapturePlan? {
        val claim = session.context.pickedContinentClaim ?: return null
        val allContinentCountryIds = session.context.pickedContinentCountryIds
        if (allContinentCountryIds.isEmpty()) {
            return null
        }
        val ownedContinentCountryIds = ownedCountryIds(
            session = session,
            countryIds = allContinentCountryIds,
        )
        val unownedContinentCountryIds = allContinentCountryIds - ownedContinentCountryIds
        val roots = allOwnedRoots(session)
        val rootCountryIds = roots.map(AttackForestRoot::countryId).toSet()
        return JeffreyContinentCapturePlan(
            continentId = claim.continentId,
            allContinentCountryIds = allContinentCountryIds,
            ownedContinentCountryIds = ownedContinentCountryIds,
            unownedContinentCountryIds = unownedContinentCountryIds,
            rootCountryIds = rootCountryIds,
            forest = attackForestBuilder.buildForest(
                roots = roots,
                targetCountryIds = unownedContinentCountryIds,
                board = attackBoard(session),
                rules = AttackForestRules(
                    pathRules = AttackPathRules(
                        blockedOwnerIds = setOf(session.memory.playerId),
                    )
                ),
            ),
            startOwnedContinentTroops = troopCountInside(
                session = session,
                continentCountryIds = allContinentCountryIds,
                ownedByJeffrey = true,
            ),
        )
    }

    private fun continentCaptureUnavailableReason(session: JeffreyAiSession): String {
        val continentCountryIds = session.context.pickedContinentCountryIds
        if (session.context.pickedContinentClaim == null || continentCountryIds.isEmpty()) {
            return "no picked continent"
        }
        val myTroops = troopCountInside(
            session = session,
            continentCountryIds = continentCountryIds,
            ownedByJeffrey = true,
        )
        val opponentTroops = troopCountInside(
            session = session,
            continentCountryIds = continentCountryIds,
            ownedByJeffrey = false,
        )
        return when {
            opponentTroops <= 0 -> "continent already owned"
            allOwnedRoots(session).isEmpty() -> "no owned countries"
            else -> "no valid continent capture attack, myTroops=$myTroops, opponentTroops=$opponentTroops"
        }
    }

    private fun continentConsolidateTarget(session: JeffreyAiSession): JeffreyContinentConsolidateTarget? {
        val continentCountryIds = session.context.pickedContinentCountryIds
        if (session.context.pickedContinentClaim == null || continentCountryIds.isEmpty()) {
            return null
        }
        val board = attackBoard(session)
        val network = continentNetwork(
            session = session,
            continentCountryIds = continentCountryIds,
            board = board,
        )
        if (network.isEmpty()) {
            return null
        }

        return board.countries.values
            .asSequence()
            .filter { country -> country.ownerId == session.memory.playerId }
            .filter { country -> country.countryId !in network }
            .filter { country -> country.troopCount >= MIN_CONSOLIDATE_SOURCE_TROOPS }
            .sortedWith(
                compareByDescending<AttackCountry> { country -> country.troopCount }
                    .thenBy { country -> country.countryId }
            )
            .mapNotNull { source ->
                consolidateConnectorTarget(
                    source = source,
                    network = network,
                    board = board,
                    playerId = session.memory.playerId,
                )
            }
            .firstOrNull()
    }

    private fun consolidateConnectorTarget(
        source: AttackCountry,
        network: Set<String>,
        board: AttackBoard,
        playerId: String,
    ): JeffreyContinentConsolidateTarget? {
        val maxConnectorTroops = if (source.troopCount >= STRONG_CONSOLIDATE_SOURCE_TROOPS) {
            STRONG_CONSOLIDATE_CONNECTOR_TROOPS
        } else {
            WEAK_CONSOLIDATE_CONNECTOR_TROOPS
        }
        return board.connectedCountries[source.countryId].orEmpty()
            .asSequence()
            .mapNotNull { countryId -> board.countries[countryId] }
            .filter { connector -> connector.ownerId != playerId }
            .filter { connector -> connector.troopCount in 1..maxConnectorTroops }
            .mapNotNull { connector ->
                val networkCountry = board.connectedCountries[connector.countryId].orEmpty()
                    .filter { countryId -> countryId in network }
                    .minOrNull()
                    ?: return@mapNotNull null
                JeffreyContinentConsolidateTarget(
                    attackerCountry = source.countryId,
                    defenderCountry = connector.countryId,
                    networkCountry = networkCountry,
                    attackerTroops = source.troopCount,
                    defenderTroops = connector.troopCount,
                )
            }
            .sortedWith(
                compareBy<JeffreyContinentConsolidateTarget> { target -> target.defenderTroops }
                    .thenBy { target -> target.defenderCountry }
                    .thenBy { target -> target.networkCountry }
            )
            .firstOrNull()
    }

    private fun continentNetwork(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
        board: AttackBoard,
    ): Set<String> {
        val ownedContinentCountryIds = continentCountryIds
            .filter { countryId -> board.countries[countryId]?.ownerId == session.memory.playerId }
            .toSet()
        return countryNetworkFinder.findContinentNetwork(
            seedCountryIds = ownedContinentCountryIds,
            ownerId = session.memory.playerId,
            board = board,
        )
    }

    private fun continentConsolidateUnavailableReason(session: JeffreyAiSession): String {
        val continentCountryIds = session.context.pickedContinentCountryIds
        if (session.context.pickedContinentClaim == null || continentCountryIds.isEmpty()) {
            return "no picked continent"
        }
        val board = attackBoard(session)
        val network = continentNetwork(
            session = session,
            continentCountryIds = continentCountryIds,
            board = board,
        )
        return if (network.isEmpty()) {
            "no owned country in selected continent"
        } else {
            "no outside stack can connect to continent network"
        }
    }

    private fun troopCountInside(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
        ownedByJeffrey: Boolean,
    ): Int =
        continentCountryIds.sumOf { countryId ->
            val country = session.context.countryStates[countryId] ?: return@sumOf 0
            val isJeffreyCountry = country.ownerId == session.memory.playerId
            if (isJeffreyCountry == ownedByJeffrey) country.troopCount else 0
        }

    private fun ownedCountryIds(
        session: JeffreyAiSession,
        countryIds: Set<String>,
    ): Set<String> =
        countryIds
            .filter { countryId ->
                val country = session.context.countryStates[countryId] ?: return@filter false
                country.ownerId == session.memory.playerId
            }
            .toSet()

    private fun allOwnedRoots(session: JeffreyAiSession): List<AttackForestRoot> =
        session.context.countryStates
            .mapNotNull { (countryId, country) ->
                if (country.ownerId != session.memory.playerId) {
                    return@mapNotNull null
                }
                AttackForestRoot(
                    countryId = countryId,
                    availableTroops = country.troopCount + session.context.draftTroopsRemaining + session.context.cardResourceGain,
                    draftedTroops = session.context.draftTroopsRemaining + session.context.cardResourceGain,
                )
            }
            .sortedWith(
                compareByDescending<AttackForestRoot> { root -> root.availableTroops }
                    .thenBy { root -> root.countryId }
            )

    private fun attackBoard(session: JeffreyAiSession): AttackBoard =
        AttackBoard(
            countries = session.context.countryStates.map { (countryId, country) ->
                countryId to AttackCountry(
                    countryId = countryId,
                    ownerId = country.ownerId,
                    troopCount = country.troopCount,
                )
            }.toMap(),
            connectedCountries = session.context.adjacentCountryIdsByCountry,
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
    private const val MIN_CONSOLIDATE_SOURCE_TROOPS = 3
    private const val STRONG_CONSOLIDATE_SOURCE_TROOPS = 5
    private const val WEAK_CONSOLIDATE_CONNECTOR_TROOPS = 2
    private const val STRONG_CONSOLIDATE_CONNECTOR_TROOPS = 3
    private const val OWNED_CLAIM_STRENGTH = 100
    private const val UNOWNED_CLAIM_CAP = 99
    private const val NEARBY_ONLY_CLAIM_CAP = 49
    private const val NO_CLAIM_STRENGTH = 0
    private const val NEARBY_TROOP_WEIGHT = 0.5
    private const val NEARBY_COUNTRY_DISTANCE = 2
}

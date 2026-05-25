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
    private val attackPathFinder = AttackPathFinder()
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
        val continentCountryIds = session.context.pickedContinentCountryIds
        if (continentCountryIds.isEmpty()) {
            return null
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
        val requiredTroops = opponentTroops * CAPTURE_START_MULTIPLIER
        val potentialMyTroops = myTroops + session.context.cardResourceGain
        val needsCards = myTroops < requiredTroops && potentialMyTroops >= requiredTroops
        if (opponentTroops <= 0 || potentialMyTroops < requiredTroops) {
            return null
        }
        val startCountry = largestOwnedCountryInside(
            session = session,
            continentCountryIds = continentCountryIds,
        ) ?: return null
        val steps = captureSteps(
            session = session,
            startCountry = startCountry,
            continentCountryIds = continentCountryIds,
            availableTroops = potentialMyTroops,
        )
        if (steps.isEmpty()) {
            return null
        }
        return JeffreyContinentCapturePlan(
            continentId = claim.continentId,
            continentCountryIds = continentCountryIds,
            startCountry = startCountry,
            steps = steps,
            startMyTroops = myTroops,
            startOpponentTroops = opponentTroops,
            stopMyTroopCutoff = opponentTroops * CAPTURE_STOP_MULTIPLIER,
            needsCards = needsCards,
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
            myTroops + session.context.cardResourceGain < opponentTroops * CAPTURE_START_MULTIPLIER ->
                "continent capture requires ${CAPTURE_START_MULTIPLIER}x troops, myTroops=$myTroops, cardTroops=${session.context.cardResourceGain}, opponentTroops=$opponentTroops"
            largestOwnedCountryInside(session, continentCountryIds) == null -> "no owned country in selected continent"
            else -> "no path to capture continent"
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

    private fun largestOwnedCountryInside(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): String? =
        continentCountryIds
            .mapNotNull { countryId ->
                val country = session.context.countryStates[countryId] ?: return@mapNotNull null
                if (country.ownerId == session.memory.playerId) {
                    CaptureSource(countryId, country.troopCount)
                } else {
                    null
                }
            }
            .maxWithOrNull(
                compareBy<CaptureSource> { source -> source.troopCount }
                    .thenByDescending { source -> source.countryId }
            )
            ?.countryId

    private fun captureSteps(
        session: JeffreyAiSession,
        startCountry: String,
        continentCountryIds: Set<String>,
        availableTroops: Int,
    ): List<JeffreyContinentCaptureStep> {
        val targetCountryIds = continentCountryIds
            .filter { countryId -> session.context.countryStates[countryId]?.ownerId != session.memory.playerId }
            .toSet()
        val forest = attackForestBuilder.buildForest(
            roots = listOf(
                AttackForestRoot(
                    countryId = startCountry,
                    availableTroops = availableTroops,
                    draftedTroops = session.context.cardResourceGain,
                )
            ),
            targetCountryIds = targetCountryIds,
            board = attackBoard(session),
            rules = AttackForestRules(
                pathRules = AttackPathRules(
                    blockedOwnerIds = setOf(session.memory.playerId),
                )
            ),
        )
        return if (forest.unreachableCountryIds.isEmpty()) {
            forest.toCaptureSteps()
        } else {
            partialCaptureSteps(
                session = session,
                startCountry = startCountry,
                targetCountryIds = targetCountryIds,
                availableTroops = availableTroops,
            )
        }
    }

    private fun partialCaptureSteps(
        session: JeffreyAiSession,
        startCountry: String,
        targetCountryIds: Set<String>,
        availableTroops: Int,
    ): List<JeffreyContinentCaptureStep> {
        val board = attackBoard(session)
        val path = targetCountryIds
            .mapNotNull { targetCountryId ->
                attackPathFinder.candidatePaths(
                    sources = listOf(
                        AttackPathSource(
                            countryId = startCountry,
                            availableTroops = availableTroops,
                            draftedTroops = session.context.cardResourceGain,
                        )
                    ),
                    targetCountryIds = setOf(targetCountryId),
                    board = board,
                    rules = AttackPathRules(
                        blockedOwnerIds = setOf(session.memory.playerId),
                        blockedCountryIds = targetCountryIds - targetCountryId,
                    ),
                ).singleOrNull()
            }
            .filter { path -> availableTroops >= path.captureCost * PARTIAL_CAPTURE_COST_MULTIPLIER }
            .minWithOrNull(
                compareBy<AttackPath>(
                    AttackPath::cost,
                    AttackPath::captureCost,
                    { path -> path.targetCountryId.orEmpty() },
                )
            )
            ?: return emptyList()

        return path.targets.toCaptureSteps()
    }

    private fun AttackForest.toCaptureSteps(): List<JeffreyContinentCaptureStep> =
        executionTargets().toCaptureSteps()

    private fun List<AttackTarget>.toCaptureSteps(): List<JeffreyContinentCaptureStep> =
        mapNotNull { target ->
            val attackerCountry = target.attackCountryId ?: return emptyList()
            JeffreyContinentCaptureStep(
                attackerCountry = attackerCountry,
                defenderCountry = target.countryId,
            )
        }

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

    private data class CaptureSource(
        val countryId: String,
        val troopCount: Int,
    )

    private const val MIN_CLAIM_STRENGTH = 50
    private const val CAPTURE_START_MULTIPLIER = 2.5
    private const val PARTIAL_CAPTURE_COST_MULTIPLIER = 3
    private const val CAPTURE_STOP_MULTIPLIER = 1.5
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

package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.math.*
import kotlin.random.*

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

class JeffreyContinentObjective(
    private val claim: JeffreyContinentClaim?,
    noClaimReason: String? = null,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyContinentGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? =
        claim?.let { claim ->
            "selectedContinent=${claim.continentId}, strength=${claim.strength}, insideTroops=${claim.insideTroops}, nearbyTroops=${claim.nearbyTroops}, strongestOpponentInsideTroops=${claim.strongestOpponentInsideTroops}, troopsToConquer=${claim.troopsToConquer}, isOwned=${claim.isOwned}"
        } ?: noClaimReason
    override fun commentReason(session: JeffreyAiSession): String =
        claim?.let { claim ->
            "strength=${claim.strength}, insideTroops=${claim.insideTroops}, nearbyTroops=${claim.nearbyTroops}, strongestOpponentInsideTroops=${claim.strongestOpponentInsideTroops}, troopsToConquer=${claim.troopsToConquer}, isOwned=${claim.isOwned}"
        } ?: statusReason.orEmpty()

    override fun commentDecision(session: JeffreyAiSession): String? =
        claim?.continentId

    override fun createFortifyAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? =
        if (claim != null && session.context.phase == TurnPhase.Fortify) findFortifyMove(session)?.let { move ->
            GameAction.FortifyCountry(
                actionIndex = session.context.nextActionIndex,
                sourceCountry = move.sourceCountry,
                targetCountry = move.targetCountry,
                numberTroops = move.numberTroops,
                playerId = session.memory.playerId,
            )
        } else null

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus =
        if (
            claim != null &&
            session.context.phase == TurnPhase.Fortify &&
            findFortifyMove(session) != null
        ) {
            AiObjectiveStatus.Active
        } else {
            AiObjectiveStatus.NoAction
        }

    private fun findFortifyMove(session: JeffreyAiSession): ContinentFortifyMove? {
        val continentCountryIds = session.context.pickedContinentCountryIds
        if (continentCountryIds.isEmpty()) {
            return null
        }

        return bestExternalFortifyMove(
            session = session,
            continentCountryIds = continentCountryIds,
        ) ?: bestInternalFortifyMove(
            session = session,
            continentCountryIds = continentCountryIds,
        )
    }

    private fun bestExternalFortifyMove(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): ContinentFortifyMove? {
        return continentCountryIds
            .filter { targetCountry -> session.context.countryStates[targetCountry]?.ownerId == session.memory.playerId }
            .mapNotNull { targetCountry ->
                largestSourceForTarget(
                    session = session,
                    targetCountry = targetCountry,
                    allowedSource = { sourceCountry -> sourceCountry !in continentCountryIds },
                )?.let { source ->
                    val targetTroops = session.context.countryStates[targetCountry]?.troopCount ?: return@let null
                    ContinentFortifyMove(
                        sourceCountry = source.countryId,
                        targetCountry = targetCountry,
                        numberTroops = source.troopCount - 1,
                        score = source.troopCount + targetTroops,
                    )
                }
            }
            .maxWithOrNull(compareBy<ContinentFortifyMove> { move -> move.score }
                .thenBy { move -> move.numberTroops })
    }

    private fun bestInternalFortifyMove(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): ContinentFortifyMove? =
        continentCountryIds
            .filter { targetCountry -> session.context.countryStates[targetCountry]?.ownerId == session.memory.playerId }
            .mapNotNull { targetCountry ->
                val weakestEnemy = weakestAdjacentEnemy(
                    session = session,
                    targetCountry = targetCountry,
                    continentCountryIds = continentCountryIds,
                ) ?: return@mapNotNull null
                val source = largestSourceForTarget(
                    session = session,
                    targetCountry = targetCountry,
                    allowedSource = { sourceCountry -> sourceCountry in continentCountryIds },
                ) ?: return@mapNotNull null
                val targetTroops = session.context.countryStates[targetCountry]?.troopCount ?: return@mapNotNull null
                ContinentFortifyMove(
                    sourceCountry = source.countryId,
                    targetCountry = targetCountry,
                    numberTroops = source.troopCount - 1,
                    score = source.troopCount + targetTroops - weakestEnemy.troopCount,
                )
            }
            .maxWithOrNull(compareBy<ContinentFortifyMove> { move -> move.score }
                .thenBy { move -> move.numberTroops })

    private fun largestSourceForTarget(
        session: JeffreyAiSession,
        targetCountry: String,
        allowedSource: (String) -> Boolean,
    ): FortifySource? {
        val connectedOwnedCountryIds = connectedOwnedCountryIds(
            session = session,
            sourceCountry = targetCountry,
        )

        return connectedOwnedCountryIds
            .filter { sourceCountry -> sourceCountry != targetCountry }
            .filter(allowedSource)
            .mapNotNull { sourceCountry ->
                val source = session.context.countryStates[sourceCountry] ?: return@mapNotNull null
                if (source.ownerId == session.memory.playerId && source.troopCount > 1) {
                    FortifySource(
                        countryId = sourceCountry,
                        troopCount = source.troopCount,
                    )
                } else {
                    null
                }
            }
            .maxByOrNull(FortifySource::troopCount)
    }

    private fun weakestAdjacentEnemy(
        session: JeffreyAiSession,
        targetCountry: String,
        continentCountryIds: Set<String>,
    ): FortifyEnemy? =
        session.context.adjacentCountryIdsByCountry[targetCountry].orEmpty()
            .filter { enemyCountry -> enemyCountry in continentCountryIds }
            .mapNotNull { enemyCountry ->
                val enemy = session.context.countryStates[enemyCountry] ?: return@mapNotNull null
                if (enemy.ownerId != session.memory.playerId) {
                    FortifyEnemy(
                        countryId = enemyCountry,
                        troopCount = enemy.troopCount,
                    )
                } else {
                    null
                }
            }
            .minByOrNull(FortifyEnemy::troopCount)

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

    private data class ContinentFortifyMove(
        val sourceCountry: String,
        val targetCountry: String,
        val numberTroops: Int,
        val score: Int,
    )

    private data class FortifySource(
        val countryId: String,
        val troopCount: Int,
    )

    private data class FortifyEnemy(
        val countryId: String,
        val troopCount: Int,
    )
}

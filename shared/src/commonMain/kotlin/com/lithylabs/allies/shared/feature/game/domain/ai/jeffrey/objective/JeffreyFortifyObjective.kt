package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

/**
 * Fortifies around the selected continent plan.
 *
 * For an uncaptured continent, it first moves connected outside troops into the continent, then
 * merges disconnected outside stacks, then prepares the lowest-troop continent target. For a
 * captured continent, it moves the largest internal stack to an open border, or moves another
 * internal stack to a different border if the largest stack is already on a border.
 *
 * If none of those continent-specific moves exists, it may use a specific desired fortify from
 * another goal. It does not create a generic fallback fortify action.
 */
class JeffreyFortifyObjective(
    private val claim: JeffreyContinentClaim?,
    noClaimReason: String? = null,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyFortifyGoal
    override val commentName: String = "Fortify"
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
        findFortifyMove(session)?.let { move -> "${move.sourceCountry} -> ${move.targetCountry}" }
            ?: claim?.continentId

    override fun createFortifyAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val move = if (session.context.phase == TurnPhase.Fortify) {
            findFortifyMove(session)
        } else {
            null
        } ?: return null
        return GameAction.FortifyCountry(
            actionIndex = session.context.nextActionIndex,
            sourceCountry = move.sourceCountry,
            targetCountry = move.targetCountry,
            numberTroops = move.numberTroops,
            playerId = session.memory.playerId,
        )
    }

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus {
        val fortifyMove = findFortifyMove(session)
        return if (
            session.context.phase == TurnPhase.Fortify &&
            fortifyMove != null
        ) {
            AiObjectiveStatus.Active
        } else {
            AiObjectiveStatus.Success
        }
    }

    private fun findFortifyMove(session: JeffreyAiSession): FortifyMove? {
        val claim = claim
        val continentCountryIds = session.context.pickedContinentCountryIds
        val continentMove = if (claim != null && continentCountryIds.isNotEmpty()) {
            if (claim.isOwned) {
                largestStackToOpenBorder(session, continentCountryIds)
                    ?: internalTroopsToDifferentBorder(session, continentCountryIds)
            } else {
                externalIntoContinent(session, continentCountryIds)
                    ?: mergeDisconnectedExternalTroops(session, continentCountryIds)
                    ?: fortifyTowardWeakestContinentTarget(session, continentCountryIds)
            }
        } else {
            null
        }
        return continentMove ?: desiredFortifyMove(session)
    }

    private fun desiredFortifyMove(session: JeffreyAiSession): FortifyMove? {
        val desired = session.context.desiredFortify ?: return null
        val source = session.context.countryStates[desired.sourceCountryId] ?: return null
        val target = session.context.countryStates[desired.targetCountryId] ?: return null
        if (
            source.ownerId != session.memory.playerId ||
            target.ownerId != session.memory.playerId ||
            desired.targetCountryId !in connectedOwnedCountryIds(session, desired.sourceCountryId)
        ) {
            return null
        }
        val movableTroops = source.troopCount - 1
        val troopsToMove = minOf(movableTroops, desired.desiredTroops)
        if (troopsToMove <= 0) {
            return null
        }
        return FortifyMove(
            sourceCountry = desired.sourceCountryId,
            targetCountry = desired.targetCountryId,
            numberTroops = troopsToMove,
            score = troopsToMove,
        )
    }

    private fun externalIntoContinent(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): FortifyMove? =
        ownedContinentCountryIds(session, continentCountryIds)
            .mapNotNull { targetCountry ->
                val source = largestSourceForTarget(
                    session = session,
                    targetCountry = targetCountry,
                    allowedSource = { sourceCountry -> sourceCountry !in continentCountryIds },
                ) ?: return@mapNotNull null
                val targetTroops = session.context.countryStates[targetCountry]?.troopCount ?: return@mapNotNull null
                FortifyMove(
                    sourceCountry = source.countryId,
                    targetCountry = targetCountry,
                    numberTroops = source.troopCount - 1,
                    score = source.troopCount + targetTroops,
                )
            }
            .maxWithOrNull(
                compareBy<FortifyMove> { move -> move.score }
                    .thenBy { move -> move.numberTroops }
            )

    private fun mergeDisconnectedExternalTroops(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): FortifyMove? {
        val continentNetwork = continentNetworkCountryIds(session, continentCountryIds)
        return ownedCountryComponents(session)
            .filter { component -> component.none { countryId -> countryId in continentNetwork } }
            .mapNotNull { component ->
                val source = component
                    .mapNotNull { countryId -> fortifySource(session, countryId) }
                    .filter { source -> source.troopCount > 1 }
                    .maxWithOrNull(
                        compareBy<FortifySource> { source -> source.troopCount }
                            .thenByDescending(FortifySource::countryId)
                    ) ?: return@mapNotNull null
                val target = component
                    .filter { countryId -> countryId != source.countryId }
                    .minWithOrNull(
                        compareBy<String>(
                            { countryId -> shortestOwnedDistance(session, source.countryId, countryId) ?: Int.MAX_VALUE },
                            { countryId -> -(session.context.countryStates[countryId]?.troopCount ?: 0) },
                            { countryId -> countryId },
                        )
                    ) ?: return@mapNotNull null
                FortifyMove(
                    sourceCountry = source.countryId,
                    targetCountry = target,
                    numberTroops = source.troopCount - 1,
                    score = source.troopCount * 100 - (shortestOwnedDistance(session, source.countryId, target) ?: 0),
                )
            }
            .maxWithOrNull(
                compareBy<FortifyMove> { move -> move.score }
                    .thenByDescending { move -> move.sourceCountry }
            )
    }

    private fun fortifyTowardWeakestContinentTarget(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): FortifyMove? {
        val target = weakestUnownedContinentCountry(session, continentCountryIds) ?: return null
        val adjacentOwnedCountryIds = session.context.adjacentCountryIdsByCountry[target.countryId].orEmpty()
            .filter { countryId -> session.context.countryStates[countryId]?.ownerId == session.memory.playerId }
            .toSet()
        if (adjacentOwnedCountryIds.isEmpty()) {
            return null
        }
        val sources = ownedSources(session)
            .filter { source -> source.troopCount > 1 }
            .sortedWith(
                compareByDescending<FortifySource> { source -> source.troopCount }
                    .thenBy(FortifySource::countryId)
            )
        val largest = sources.firstOrNull() ?: return null
        if (largest.countryId in adjacentOwnedCountryIds) {
            val source = sources
                .drop(1)
                .firstOrNull { source -> largest.countryId in connectedOwnedCountryIds(session, source.countryId) }
                ?: return null
            return FortifyMove(
                sourceCountry = source.countryId,
                targetCountry = largest.countryId,
                numberTroops = source.troopCount - 1,
                score = source.troopCount,
            )
        }
        val targetCountry = adjacentOwnedCountryIds
            .filter { countryId -> countryId in connectedOwnedCountryIds(session, largest.countryId) }
            .minWithOrNull(
                compareBy<String>(
                    { countryId -> shortestOwnedDistance(session, largest.countryId, countryId) ?: Int.MAX_VALUE },
                    { countryId -> session.context.countryStates[countryId]?.troopCount ?: Int.MAX_VALUE },
                    { countryId -> countryId },
                )
            ) ?: return null
        return FortifyMove(
            sourceCountry = largest.countryId,
            targetCountry = targetCountry,
            numberTroops = largest.troopCount - 1,
            score = largest.troopCount,
        )
    }

    private fun largestStackToOpenBorder(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): FortifyMove? {
        val borders = borderCountryIds(session, continentCountryIds)
        if (borders.isEmpty()) {
            return null
        }
        val source = ownedContinentSources(session, continentCountryIds)
            .maxWithOrNull(
                compareBy<FortifySource> { source -> source.troopCount }
                    .thenByDescending(FortifySource::countryId)
            ) ?: return null
        if (source.countryId in borders) {
            return null
        }
        val target = bestBorderTarget(session, source.countryId, borders) ?: return null
        return FortifyMove(
            sourceCountry = source.countryId,
            targetCountry = target,
            numberTroops = source.troopCount - 1,
            score = source.troopCount,
        )
    }

    private fun internalTroopsToDifferentBorder(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): FortifyMove? {
        val borders = borderCountryIds(session, continentCountryIds)
        if (borders.size < 2) {
            return null
        }
        val source = ownedContinentSources(session, continentCountryIds)
            .filter { source -> source.countryId !in borders }
            .maxWithOrNull(
                compareBy<FortifySource> { source -> source.troopCount }
                    .thenByDescending(FortifySource::countryId)
            ) ?: return null
        val target = bestBorderTarget(session, source.countryId, borders) ?: return null
        return FortifyMove(
            sourceCountry = source.countryId,
            targetCountry = target,
            numberTroops = source.troopCount - 1,
            score = source.troopCount,
        )
    }

    private fun largestSourceForTarget(
        session: JeffreyAiSession,
        targetCountry: String,
        allowedSource: (String) -> Boolean,
    ): FortifySource? =
        connectedOwnedCountryIds(session, targetCountry)
            .filter { sourceCountry -> sourceCountry != targetCountry }
            .filter(allowedSource)
            .mapNotNull { sourceCountry -> fortifySource(session, sourceCountry) }
            .filter { source -> source.troopCount > 1 }
            .maxWithOrNull(
                compareBy<FortifySource> { source -> source.troopCount }
                    .thenByDescending(FortifySource::countryId)
            )

    private fun bestBorderTarget(
        session: JeffreyAiSession,
        sourceCountry: String,
        borders: Set<String>,
    ): String? =
        borders
            .filter { border -> border != sourceCountry }
            .filter { border -> border in connectedOwnedCountryIds(session, sourceCountry) }
            .minWithOrNull(
                compareBy<String>(
                    { countryId -> session.context.countryStates[countryId]?.troopCount ?: Int.MAX_VALUE },
                    { countryId -> shortestOwnedDistance(session, sourceCountry, countryId) ?: Int.MAX_VALUE },
                    { countryId -> countryId },
                )
            )

    private fun weakestUnownedContinentCountry(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): FortifyEnemy? =
        continentCountryIds
            .mapNotNull { countryId ->
                val country = session.context.countryStates[countryId] ?: return@mapNotNull null
                if (country.ownerId != session.memory.playerId) {
                    FortifyEnemy(countryId = countryId, troopCount = country.troopCount)
                } else {
                    null
                }
            }
            .minWithOrNull(
                compareBy<FortifyEnemy> { enemy -> enemy.troopCount }
                    .thenBy(FortifyEnemy::countryId)
            )

    private fun borderCountryIds(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): Set<String> =
        ownedContinentCountryIds(session, continentCountryIds)
            .filter { countryId ->
                session.context.adjacentCountryIdsByCountry[countryId].orEmpty()
                    .any { adjacentCountryId -> session.context.countryStates[adjacentCountryId]?.ownerId != session.memory.playerId }
            }
            .toSet()

    private fun ownedContinentCountryIds(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): List<String> =
        continentCountryIds
            .filter { countryId -> session.context.countryStates[countryId]?.ownerId == session.memory.playerId }
            .sorted()

    private fun ownedContinentSources(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): List<FortifySource> =
        ownedContinentCountryIds(session, continentCountryIds)
            .mapNotNull { countryId -> fortifySource(session, countryId) }
            .filter { source -> source.troopCount > 1 }

    private fun continentNetworkCountryIds(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): Set<String> =
        ownedContinentCountryIds(session, continentCountryIds)
            .flatMap { countryId -> connectedOwnedCountryIds(session, countryId) }
            .toSet()

    private fun ownedCountryComponents(session: JeffreyAiSession): List<Set<String>> {
        val remaining = session.context.countryStates
            .filterValues { country -> country.ownerId == session.memory.playerId }
            .keys
            .toMutableSet()
        val components = mutableListOf<Set<String>>()
        while (remaining.isNotEmpty()) {
            val countryId = remaining.minOrNull() ?: break
            val component = connectedOwnedCountryIds(session, countryId)
            components += component
            remaining.removeAll(component)
        }
        return components
    }

    private fun ownedSources(session: JeffreyAiSession): List<FortifySource> =
        session.context.countryStates.mapNotNull { (countryId, _) -> fortifySource(session, countryId) }

    private fun fortifySource(
        session: JeffreyAiSession,
        countryId: String,
    ): FortifySource? {
        val country = session.context.countryStates[countryId] ?: return null
        return if (country.ownerId == session.memory.playerId) {
            FortifySource(countryId = countryId, troopCount = country.troopCount)
        } else {
            null
        }
    }

    private fun shortestOwnedDistance(
        session: JeffreyAiSession,
        sourceCountry: String,
        targetCountry: String,
    ): Int? {
        val ownerId = session.context.countryStates[sourceCountry]?.ownerId ?: return null
        if (session.context.countryStates[targetCountry]?.ownerId != ownerId) {
            return null
        }
        val visited = mutableSetOf<String>()
        val pending = ArrayDeque<Pair<String, Int>>()
        pending.add(sourceCountry to 0)
        while (pending.isNotEmpty()) {
            val (countryId, distance) = pending.removeFirst()
            if (!visited.add(countryId)) {
                continue
            }
            if (countryId == targetCountry) {
                return distance
            }
            session.context.adjacentCountryIdsByCountry[countryId].orEmpty()
                .filter { adjacentCountryId -> session.context.countryStates[adjacentCountryId]?.ownerId == ownerId }
                .filterNot { adjacentCountryId -> adjacentCountryId in visited }
                .forEach { adjacentCountryId -> pending.add(adjacentCountryId to distance + 1) }
        }
        return null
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

    private data class FortifyMove(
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

package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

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
        claim?.continentId

    override fun createFortifyAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val move = if (session.context.phase == TurnPhase.Fortify) {
            findFortifyMove(session)
        } else {
            null
        }
        return if (move != null) {
            GameAction.FortifyCountry(
                actionIndex = session.context.nextActionIndex,
                sourceCountry = move.sourceCountry,
                targetCountry = move.targetCountry,
                numberTroops = move.numberTroops,
                playerId = session.memory.playerId,
            )
        } else {
            null
        }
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
            AiObjectiveStatus.NoAction
        }
    }

    private fun findFortifyMove(session: JeffreyAiSession): FortifyMove? {
        val continentCountryIds = session.context.pickedContinentCountryIds
        val continentMove = if (claim != null && continentCountryIds.isNotEmpty()) {
            bestExternalFortifyMove(
                session = session,
                continentCountryIds = continentCountryIds,
            ) ?: bestInternalFortifyMove(
                session = session,
                continentCountryIds = continentCountryIds,
            )
        } else {
            null
        }
        return continentMove ?: bestAnyConnectedFortifyMove(session)
    }

    private fun bestExternalFortifyMove(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): FortifyMove? {
        return continentCountryIds
            .filter { targetCountry -> session.context.countryStates[targetCountry]?.ownerId == session.memory.playerId }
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
            .maxWithOrNull(compareBy<FortifyMove> { move -> move.score }
                .thenBy { move -> move.numberTroops })
    }

    private fun bestInternalFortifyMove(
        session: JeffreyAiSession,
        continentCountryIds: Set<String>,
    ): FortifyMove? =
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
                FortifyMove(
                    sourceCountry = source.countryId,
                    targetCountry = targetCountry,
                    numberTroops = source.troopCount - 1,
                    score = source.troopCount + targetTroops - weakestEnemy.troopCount,
                )
            }
            .maxWithOrNull(compareBy<FortifyMove> { move -> move.score }
                .thenBy { move -> move.numberTroops })

    private fun bestAnyConnectedFortifyMove(session: JeffreyAiSession): FortifyMove? =
        session.context.countryStates
            .filter { (_, country) ->
                country.ownerId == session.memory.playerId && country.troopCount > 1
            }
            .mapNotNull { (sourceCountry, source) ->
                val targetCountry = connectedOwnedCountryIds(
                    session = session,
                    sourceCountry = sourceCountry,
                )
                    .filter { countryId -> countryId != sourceCountry }
                    .minWithOrNull(
                        compareBy<String>(
                            { countryId -> session.context.countryStates[countryId]?.troopCount ?: Int.MAX_VALUE },
                            { countryId -> countryId },
                        )
                    ) ?: return@mapNotNull null

                FortifyMove(
                    sourceCountry = sourceCountry,
                    targetCountry = targetCountry,
                    numberTroops = source.troopCount - 1,
                    score = source.troopCount,
                )
            }
            .maxWithOrNull(
                compareBy<FortifyMove> { move -> move.score }
                    .thenByDescending { move -> move.sourceCountry }
            )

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

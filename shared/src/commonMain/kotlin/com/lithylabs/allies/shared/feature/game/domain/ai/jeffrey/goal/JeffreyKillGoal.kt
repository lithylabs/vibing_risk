package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.math.*

/**
 * Goal skill for finding full-player kill opportunities with attack forests.
 *
 * A kill candidate is only selected when every country owned by the target player is reachable
 * from Jeffrey-owned roots and the assigned forest roots can afford their attack trees. Each
 * root's required troops are its assigned attack cost with the shared kill safety multiplier.
 * Root deficits must fit inside the current draft pool, which is draft troops plus optional trade
 * troops.
 *
 * Viability is then checked against Jeffrey's total post-kill army. The planner subtracts the
 * required root troops from all currently owned troops, adds unused draft pool, and adds an
 * estimated card value for the kill. That remaining value must clear a kill buffer equal to half
 * of the target's largest country stack, with a minimum of 15 troops. Card value is the next trade
 * bonus divided by three for each card gained; it is halved unless the gained cards would force a
 * trade.
 */
data object JeffreyKillGoal : AiAnalyzer<JeffreyAiSession>, AiGoal<JeffreyAiSession> {
    private val attackForestBuilder = AttackForestBuilder()

    override fun analyze(
        session: JeffreyAiSession,
        gameState: GameState,
        action: GameAction?,
        mapConfig: MapConfig,
    ) {
        val rootCountryIds = session.context.ownedCountriesByPlayer[session.memory.playerId].orEmpty().toSet()
        if (rootCountryIds.isEmpty()) {
            session.context.pickedKillCandidate = null
            return
        }

        val board = attackBoard(
            countries = gameState.map,
            mapConfig = mapConfig,
        )
        val draftPool = session.context.draftTroopsRemaining + session.context.cardResourceGain
        val totalOwnedTroops = rootCountryIds.sumOf { countryId ->
            gameState.map[countryId]?.troopCount ?: 0
        }
        val candidates = countriesForCompletion(
            aiPlayerId = session.memory.playerId,
            ownedCountriesByPlayer = session.context.ownedCountriesByPlayer,
        ).mapNotNull { (playerId, targetCountryIds) ->
            killCandidate(
                playerId = playerId,
                targetCountryIds = targetCountryIds,
                rootCountryIds = rootCountryIds,
                countries = gameState.map,
                gameState = gameState,
                board = board,
                draftPool = draftPool,
                totalOwnedTroops = totalOwnedTroops,
                aiPlayerId = session.memory.playerId,
            )
        }

        session.context.pickedKillCandidate = candidates.minWithOrNull(
            compareBy<JeffreyKillCandidate> { candidate -> candidate.totalCost }
                .thenBy { candidate -> candidate.rootPlans.sumOf(JeffreyKillRootPlan::draftNeeded) }
                .thenBy { candidate -> candidate.killedPlayerId }
        )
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
            "candidate=${candidate.killedPlayerId}, totalCost=${candidate.totalCost}, buffer=${candidate.buffer}, cardValue=${candidate.cardValue}, remaining=${candidate.remainingTroopsAfterKill}, roots=${candidate.rootPlans.size}"
        } ?: "no affordable kill forests"

    private fun countriesForCompletion(
        aiPlayerId: String,
        ownedCountriesByPlayer: Map<String, List<String>>,
    ): Map<String, Set<String>> =
        ownedCountriesByPlayer
            .filterKeys { playerId -> playerId != aiPlayerId }
            .filterValues { countryIds -> countryIds.isNotEmpty() }
            .mapValues { (_, countryIds) -> countryIds.toSet() }

    private fun killCandidate(
        playerId: String,
        targetCountryIds: Set<String>,
        rootCountryIds: Set<String>,
        countries: Map<String, CountryState>,
        gameState: GameState,
        board: AttackBoard,
        draftPool: Int,
        totalOwnedTroops: Int,
        aiPlayerId: String,
    ): JeffreyKillCandidate? {
        if (targetCountryIds.isEmpty()) {
            return null
        }
        val roots = rootCountryIds.mapNotNull { rootCountryId ->
            val country = countries[rootCountryId] ?: return@mapNotNull null
            AttackForestRoot(
                countryId = rootCountryId,
                availableTroops = country.troopCount + draftPool,
                draftedTroops = draftPool,
            )
        }
        val forest = attackForestBuilder.buildForest(
            roots = roots,
            targetCountryIds = targetCountryIds,
            board = board,
            rules = AttackForestRules(
                pathRules = AttackPathRules(
                    blockedOwnerIds = setOf(aiPlayerId),
                )
            ),
        )
        if (forest.unreachableCountryIds.isNotEmpty()) {
            return null
        }

        val coveredCountryIds = forest.executionTargets()
            .map(AttackTarget::countryId)
            .filterTo(mutableSetOf()) { countryId -> countryId in targetCountryIds }
        if (!coveredCountryIds.containsAll(targetCountryIds)) {
            return null
        }

        val buffer = killBuffer(
            targetCountryIds = targetCountryIds,
            countries = countries,
        )
        val rootPlans = forest.roots
            .mapNotNull { root ->
                val attackCost = root.executionTargets().sumOf(AttackTarget::cost)
                if (attackCost <= 0) {
                    return@mapNotNull null
                }
                val currentTroops = countries[root.countryId]?.troopCount ?: return@mapNotNull null
                val requiredTroops = ceil(attackCost * AttackForestConfig.ATTACK_COST_SAFETY_MULTIPLIER).toInt()
                JeffreyKillRootPlan(
                    rootCountryId = root.countryId,
                    attackCost = attackCost,
                    currentTroops = currentTroops,
                    requiredTroops = requiredTroops,
                    draftNeeded = (requiredTroops - currentTroops).coerceAtLeast(0),
                )
            }
        if (rootPlans.isEmpty()) {
            return null
        }
        val draftDeficit = rootPlans.sumOf(JeffreyKillRootPlan::draftNeeded)
        if (draftDeficit > draftPool) {
            return null
        }
        val cardValue = killCardValue(
            gameState = gameState,
            targetPlayerId = playerId,
            aiPlayerId = aiPlayerId,
        )
        val remainingTroopsAfterKill = totalOwnedTroops -
            rootPlans.sumOf(JeffreyKillRootPlan::requiredTroops) +
            (draftPool - draftDeficit) +
            cardValue
        if (remainingTroopsAfterKill < buffer) {
            return null
        }

        return JeffreyKillCandidate(
            killedPlayerId = playerId,
            targetCountryIds = targetCountryIds,
            rootCountryIds = rootCountryIds,
            forest = forest,
            totalCost = rootPlans.sumOf(JeffreyKillRootPlan::attackCost),
            buffer = buffer,
            cardValue = cardValue,
            remainingTroopsAfterKill = remainingTroopsAfterKill,
            rootPlans = rootPlans,
            coveredCountryIds = targetCountryIds,
        )
    }

    private fun killBuffer(
        targetCountryIds: Set<String>,
        countries: Map<String, CountryState>,
    ): Int {
        val largestTargetStack = targetCountryIds.maxOfOrNull { countryId ->
            countries[countryId]?.troopCount ?: 0
        } ?: 0
        return max(MIN_KILL_BUFFER, ceil(largestTargetStack / 2.0).toInt())
    }

    private fun killCardValue(
        gameState: GameState,
        targetPlayerId: String,
        aiPlayerId: String,
    ): Int {
        val targetCardCount = gameState.player(targetPlayerId).cards.size
        if (targetCardCount <= 0) {
            return 0
        }
        val rawValue = (gameState.nextCardTradeBonus / CARD_VALUE_DIVISOR) * targetCardCount
        val forcesTrade = gameState.player(aiPlayerId).cards.size + targetCardCount >= FORCED_TRADE_CARD_COUNT
        return if (forcesTrade) {
            rawValue
        } else {
            rawValue / NON_FORCED_TRADE_PENALTY_DIVISOR
        }
    }

    private fun attackBoard(
        countries: Map<String, CountryState>,
        mapConfig: MapConfig,
    ): AttackBoard =
        AttackBoard(
            countries = countries.map { (countryId, country) ->
                countryId to AttackCountry(
                    countryId = countryId,
                    ownerId = country.ownerId,
                    troopCount = country.troopCount,
                )
            }.toMap(),
            connectedCountries = mapConfig.countries.associate { country ->
                country.id to country.connectedCountries.toSet()
            },
        )

    private const val MIN_KILL_BUFFER = 15
    private const val CARD_VALUE_DIVISOR = 3
    private const val NON_FORCED_TRADE_PENALTY_DIVISOR = 2
    private const val FORCED_TRADE_CARD_COUNT = 5
}

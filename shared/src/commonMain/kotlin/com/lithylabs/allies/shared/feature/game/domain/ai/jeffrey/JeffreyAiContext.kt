package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Current facts available to Jeffrey's rule AI for this turn/current board state.
 */
class JeffreyAiContext(
    var phase: TurnPhase,
    var nextActionIndex: Int,
    var draftTroopsRemaining: Int = 0,
    var cardResourceGain: Int = 0,
    val tradeableCardIds: MutableList<String> = mutableListOf(),
    var attackActionsThisTurn: Int = 0,
    val countryStates: MutableMap<String, CountryState> = mutableMapOf(),
    val adjacentCountryIdsByCountry: MutableMap<String, Set<String>> = mutableMapOf(),
    val recentActions: MutableList<GameAction> = mutableListOf(),
    val ownedCountriesByPlayer: MutableMap<String, MutableList<String>> = mutableMapOf(),
    val legalAttacks: MutableList<AiLegalAttack> = mutableListOf(),
    val continentClaims: MutableList<JeffreyContinentClaim> = mutableListOf(),
    var pickedContinentClaim: JeffreyContinentClaim? = null,
    var pickedContinentCountryIds: Set<String> = emptySet(),
    val killPathsByStartCountry: MutableMap<String, MutableList<JeffreyKillPath>> = mutableMapOf(),
    var pickedKillPath: JeffreyKillPath? = null,
    var pickedKillCandidate: JeffreyKillCandidate? = null,
    var pickedEnemy: JeffreyEnemyPick? = null,
)

data class AiLegalAttack(
    val attackerCountry: String,
    val defenderCountry: String,
    val attackerTroops: Int,
    val defenderTroops: Int,
    val defenderPlayerId: String,
)

data class JeffreyContinentClaim(
    val continentId: String,
    val playerId: String,
    val insideTroops: Int,
    val nearbyTroops: Int,
    val strongestOpponentInsideTroops: Int = 0,
    val troopsToConquer: Int = 0,
    val strength: Int,
    val isOwned: Boolean,
)

data class JeffreyKillCandidate(
    val killedPlayerId: String,
    val paths: List<JeffreyKillPath>,
    val totalCost: Int,
    val coveredCountryIds: Set<String>,
)

data class JeffreyEnemyPick(
    val playerId: String,
    val reason: String,
    val targetContinentId: String? = null,
    val sourceCountryId: String? = null,
    val targetCountryId: String? = null,
)

class JeffreyKillPath(
    val startCountryId: String,
    private val previousPath: JeffreyKillPath?,
    private val attackedCountry: AttackedCountry,
) {
    val totalCost: Int
        get() = attackedCountry.aggregateCost

    val killedPlayerIds: Set<String> by lazy {
        val killedPlayerIds = previousPath?.killedPlayerIds?.toMutableSet() ?: mutableSetOf()
        attackedCountry.killedPlayerId?.let { killedPlayerId -> killedPlayerIds.add(killedPlayerId) }
        killedPlayerIds
    }

    val attackedCountries: List<AttackedCountry> by lazy {
        if (previousPath == null) {
            listOf(attackedCountry)
        } else {
            previousPath.attackedCountries + attackedCountry
        }
    }

    fun hasAttacked(countryId: String): Boolean =
        attackedCountry.countryId == countryId || previousPath?.hasAttacked(countryId) == true

    fun markKilledPlayer(playerId: String) {
        attackedCountry.killedPlayerId = playerId
    }
}

class AttackedCountry(
    val countryId: String,
    val aggregateCost: Int,
    var killedPlayerId: String? = null,
)

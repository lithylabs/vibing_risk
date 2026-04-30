package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Current facts available to Jeffrey's rule AI for this turn/current board state.
 */
class JeffreyAiContext(
    var phase: TurnPhase,
    var nextActionIndex: Int,
    var draftTroopsRemaining: Int = 0,
    var cardResourceGain: Int = 0,
    val ownedCountriesByPlayer: MutableMap<Int, MutableList<String>> = mutableMapOf(),
    val legalAttacks: MutableList<AiLegalAttack> = mutableListOf(),
    val continentClaims: MutableList<JeffreyContinentClaim> = mutableListOf(),
    var pickedContinentClaim: JeffreyContinentClaim? = null,
    val killPathsByStartCountry: MutableMap<String, MutableList<JeffreyKillPath>> = mutableMapOf(),
    var pickedKillPath: JeffreyKillPath? = null,
)

data class AiLegalAttack(
    val attackerCountry: String,
    val defenderCountry: String,
    val attackerTroops: Int,
    val defenderTroops: Int,
    val defenderPlayerId: Int,
)

data class JeffreyContinentClaim(
    val continentId: String,
    val playerId: Int,
    val insideTroops: Int,
    val nearbyTroops: Int,
    val strength: Int,
    val isOwned: Boolean,
)

class JeffreyKillPath(
    val startCountryId: String,
    private val previousPath: JeffreyKillPath?,
    private val attackedCountry: AttackedCountry,
) {
    val totalCost: Int
        get() = attackedCountry.aggregateCost

    val currentCountryId: String
        get() = attackedCountry.countryId

    val attackedCountryIdsKey: String =
        if (previousPath == null) {
            attackedCountry.countryId
        } else {
            "${previousPath.attackedCountryIdsKey},${attackedCountry.countryId}"
        }

    val killedPlayerIds: Set<Int> by lazy {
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

    fun markKilledPlayer(playerId: Int) {
        attackedCountry.killedPlayerId = playerId
    }
}

class AttackedCountry(
    val countryId: String,
    val cost: Int,
    val aggregateCost: Int,
    var killedPlayerId: Int? = null,
)

package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Current facts available to Jeffrey's rule AI for this turn/current board state.
 */
class JeffreyAiContext(
    var phase: TurnPhase,
    var nextActionIndex: Int,
    var draftTroopsRemaining: Int = 0,
    var ownedCountries: List<String> = emptyList(),
    var legalAttacks: List<AiLegalAttack> = emptyList(),
    var continentClaims: List<JeffreyContinentClaim> = emptyList(),
    var pickedContinentClaim: JeffreyContinentClaim? = null,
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

package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.state.*

/**
 * Current facts available to rule AI for this turn/current board state.
 */
data class JeffreyAiContext(
    val phase: TurnPhase,
    val nextActionIndex: Int,
    val draftTroopsRemaining: Int = 0,
    val ownedCountries: List<String> = emptyList(),
    val legalAttacks: List<AiLegalAttack> = emptyList(),
)

data class AiLegalAttack(
    val attackerCountry: String,
    val defenderCountry: String,
    val attackerTroops: Int,
    val defenderTroops: Int,
    val defenderPlayerId: Int,
)

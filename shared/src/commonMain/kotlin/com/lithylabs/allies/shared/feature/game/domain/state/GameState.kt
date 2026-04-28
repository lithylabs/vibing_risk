package com.lithylabs.allies.shared.feature.game.domain.state

import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlinx.serialization.*

@Serializable
data class GameState(
    val players: Map<Int, PlayerState>,
    val playerOrder: List<Int> = players.keys.toList(),
    val map: Map<String, CountryState>,
    val turnIndex: Int,
    val roundNumber: Int,
    val currentPlayerId: Int,
    val phase: TurnPhase,
    val resources: Int,
    val resourceGain: Int,
    val cardDeck: List<RiskCard> = emptyList(),
    val cardDiscards: List<RiskCard> = emptyList(),
    val cardHands: Map<Int, List<RiskCard>> = players.keys.associateWith { emptyList() },
    val nextCardTradeBonus: Int = 4,
    val nextActionIndex: Int = 0,
    val hasFortifiedThisTurn: Boolean = false,
    val conqueredCountryThisTurn: Boolean = false,
) {
    val playerId: Int
        get() = currentPlayerId
}

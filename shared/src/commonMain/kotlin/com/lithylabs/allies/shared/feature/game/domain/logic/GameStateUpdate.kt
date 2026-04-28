package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

data class GameStateUpdate(
    val players: Map<Int, PlayerState> = emptyMap(),
    val playerOrder: List<Int> = emptyList(),
    val map: Map<String, CountryState>? = null,
    val turnIndex: Int? = null,
    val roundNumber: Int? = null,
    val currentPlayerId: Int? = null,
    val phase: TurnPhase? = null,
    val resources: Int? = null,
    val resourceGain: Int? = null,
    val cardDeck: List<RiskCard>? = null,
    val cardDiscards: List<RiskCard>? = null,
    val cardHands: Map<Int, List<RiskCard>> = emptyMap(),
    val nextCardTradeBonus: Int? = null,
    val nextActionIndex: Int? = null,
    val hasFortifiedThisTurn: Boolean? = null,
    val conqueredCountryThisTurn: Boolean? = null,
)

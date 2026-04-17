package com.lithylabs.allies.shared.game.model

import com.lithylabs.allies.shared.game.model.cards.*
import com.lithylabs.allies.shared.game.model.player.*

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
)

package com.lithylabs.allies.game

data class GameStateUpdate(
    val players: Map<Int, PlayerState> = emptyMap(),
    val playerOrder: List<Int> = emptyList(),
    val initialMap: Map<String, CountryState>? = null,
    val turns: List<PlayerTurn> = emptyList(),
    val cardDeck: List<RiskCard>? = null,
    val cardDiscards: List<RiskCard>? = null,
    val cardHands: Map<Int, List<RiskCard>> = emptyMap(),
    val nextCardTradeBonus: Int? = null,
)

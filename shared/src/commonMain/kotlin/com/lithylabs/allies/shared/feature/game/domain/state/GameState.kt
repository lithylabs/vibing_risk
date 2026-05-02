package com.lithylabs.allies.shared.feature.game.domain.state

import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlinx.serialization.*

@Serializable
data class GameState(
    val nextActionIndex: Int = 0,
    val players: List<PlayerState>,
    val map: Map<String, CountryState>,
    val cardDeck: List<RiskCard> = emptyList(),
    val cardDiscards: List<RiskCard> = emptyList(),
    val nextCardTradeBonus: Int = 4,
    val turnIndex: Int,
    val roundNumber: Int,
    val phase: TurnPhase,
    val currentPlayerId: String,
    val playerResources: Int,
    val playerResourceGain: Int,
    val playerConquered: Boolean = false,
    val playerFortified: Boolean = false,
) {
    fun player(playerId: String): PlayerState =
        players.first { it.id == playerId }
}

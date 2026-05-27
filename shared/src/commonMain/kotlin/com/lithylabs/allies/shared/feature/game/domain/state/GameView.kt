package com.lithylabs.allies.shared.feature.game.domain.state

import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlinx.serialization.*

@Serializable
data class GameView(
    val players: List<PlayerView>,
    val map: Map<String, CountryView>,
    val turnIndex: Int,
    val roundNumber: Int,
    val currentPlayerId: String,
    val viewerPlayerId: String = currentPlayerId,
    val phase: TurnPhase,
    val resources: Int,
    val resourceGain: Int,
    val nextCardTradeBonus: Int = 4,
    val visibleCards: List<RiskCard> = emptyList(),
    val nextActionIndex: Int = 0,
    val hasFortifiedThisTurn: Boolean = false,
    val conqueredCountryThisTurn: Boolean = false,
) {
    val playerId: String
        get() = currentPlayerId

    val playerById: Map<String, PlayerView>
        get() = players.associateBy(PlayerView::id)
}

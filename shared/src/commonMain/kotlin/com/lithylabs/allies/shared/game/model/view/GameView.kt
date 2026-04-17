package com.lithylabs.allies.shared.game.model.view

import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.cards.*

data class GameView(
    val players: List<PlayerView>,
    val map: Map<String, CountryView>,
    val turnIndex: Int,
    val roundNumber: Int,
    val currentPlayerId: Int,
    val phase: TurnPhase,
    val resources: Int,
    val resourceGain: Int,
    val nextCardTradeBonus: Int = 4,
    val visibleCards: List<RiskCard> = emptyList(),
) {
    val playerId: Int
        get() = currentPlayerId

    val playerById: Map<Int, PlayerView>
        get() = players.associateBy(PlayerView::id)
}

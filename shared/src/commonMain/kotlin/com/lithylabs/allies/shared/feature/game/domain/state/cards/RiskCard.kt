package com.lithylabs.allies.shared.feature.game.domain.state.cards

data class RiskCard(
    val id: String,
    val symbol: RiskCardSymbol,
    val countryId: String? = null,
)

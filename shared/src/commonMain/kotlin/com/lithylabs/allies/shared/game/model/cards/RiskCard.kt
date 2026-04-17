package com.lithylabs.allies.shared.game.model.cards

data class RiskCard(
    val id: String,
    val symbol: RiskCardSymbol,
    val countryId: String? = null,
)

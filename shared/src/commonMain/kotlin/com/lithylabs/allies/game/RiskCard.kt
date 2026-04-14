package com.lithylabs.allies.game

data class RiskCard(
    val id: String,
    val symbol: RiskCardSymbol,
    val countryId: String? = null,
)

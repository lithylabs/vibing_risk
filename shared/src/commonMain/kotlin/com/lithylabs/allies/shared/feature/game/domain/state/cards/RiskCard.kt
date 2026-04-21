package com.lithylabs.allies.shared.feature.game.domain.state.cards

import kotlinx.serialization.*

@Serializable
data class RiskCard(
    val id: String,
    val symbol: RiskCardSymbol,
    val countryId: String? = null,
)

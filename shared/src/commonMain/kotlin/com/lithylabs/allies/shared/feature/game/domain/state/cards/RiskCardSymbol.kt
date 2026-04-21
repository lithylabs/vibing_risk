package com.lithylabs.allies.shared.feature.game.domain.state.cards

import kotlinx.serialization.*

@Serializable
enum class RiskCardSymbol {
    Infantry,
    Cavalry,
    Artillery,
    Wild,
}

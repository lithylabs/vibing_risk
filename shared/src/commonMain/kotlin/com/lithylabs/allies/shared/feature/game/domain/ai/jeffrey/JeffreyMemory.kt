package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import kotlinx.serialization.*

@Serializable
data class JeffreyMemory(
    override var lastKnownActionIndex: Int = 0,
    var playerId: String,
    var enemyPlayerId: String? = null,
): AiMemory

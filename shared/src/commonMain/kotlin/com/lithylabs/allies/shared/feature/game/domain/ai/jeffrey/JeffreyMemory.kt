package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*

data class JeffreyMemory(
    override var lastKnownActionIndex: Int = 0,
    var playerId: String,
): AiMemory

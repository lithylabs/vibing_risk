package com.lithylabs.allies.local.eventbus

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class RecoveryEvent(
    val playerId: String,
    val steps: List<GameViewStep>,
    val message: String,
    val errorCode: String? = null,
) : GameEvent

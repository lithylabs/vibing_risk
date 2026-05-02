package com.lithylabs.allies.local.eventbus

data class TurnChangedEvent(
    val playerId: String,
) : GameEvent

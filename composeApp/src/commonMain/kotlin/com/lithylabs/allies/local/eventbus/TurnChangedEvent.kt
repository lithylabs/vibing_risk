package com.lithylabs.allies.local.eventbus

data class TurnChangedEvent(
    val playerId: Int,
) : GameEvent

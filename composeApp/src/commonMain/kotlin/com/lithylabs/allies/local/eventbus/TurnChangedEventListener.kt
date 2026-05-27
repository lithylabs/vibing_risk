package com.lithylabs.allies.local.eventbus

interface TurnChangedEventListener : GameEventListener {
    fun onTurnChanged(event: TurnChangedEvent)
}

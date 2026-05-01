package com.lithylabs.allies.local.eventbus

interface PlayerUpdateEventListener : GameEventListener {
    fun onPlayerUpdate(event: PlayerUpdateEvent)
}

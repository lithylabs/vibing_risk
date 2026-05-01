package com.lithylabs.allies.local.eventbus

interface ResetEventListener : GameEventListener {
    fun onReset(event: ResetEvent)
}

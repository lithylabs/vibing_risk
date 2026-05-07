package com.lithylabs.allies.local.eventbus

interface RecoveryEventListener : GameEventListener {
    fun onRecovery(event: RecoveryEvent)
}

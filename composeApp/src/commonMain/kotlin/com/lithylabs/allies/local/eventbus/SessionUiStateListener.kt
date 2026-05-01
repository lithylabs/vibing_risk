package com.lithylabs.allies.local.eventbus

interface SessionUiStateListener : GameEventListener {
    fun onSessionUiState(event: SessionUiStateEvent)
}

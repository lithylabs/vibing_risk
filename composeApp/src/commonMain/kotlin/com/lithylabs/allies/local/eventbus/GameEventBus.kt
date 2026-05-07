package com.lithylabs.allies.local.eventbus

import kotlinx.coroutines.flow.*

class GameEventBus {
    private val events = MutableSharedFlow<GameEvent>(extraBufferCapacity = 64)

    fun publish(event: GameEvent) {
        events.tryEmit(event)
    }

    suspend fun subscribe(listener: GameEventListener) {
        events.collect { event ->
            when (event) {
                is PlayerUpdateEvent -> (listener as? PlayerUpdateEventListener)?.onPlayerUpdate(event)
                is RecoveryEvent -> (listener as? RecoveryEventListener)?.onRecovery(event)
                is TurnChangedEvent -> (listener as? TurnChangedEventListener)?.onTurnChanged(event)
            }
        }
    }
}

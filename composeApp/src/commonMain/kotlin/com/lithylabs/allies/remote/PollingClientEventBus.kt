package com.lithylabs.allies.remote

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.service.*
import kotlinx.coroutines.*
import kotlin.time.Duration.Companion.milliseconds

class PollingClientEventBus(
    private val gameApi: GameApi,
    private val pollingIntervalMs: Long = 1_000,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : ClientEventBus {
    override fun subscribeToGame(
        gameId: String,
        playerId: String,
        afterActionIndex: Int,
        listener: PlayerGameUpdateListener,
    ): EventSubscription {
        val job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var lastSeenActionIndex = afterActionIndex
            while (isActive) {
                val update = gameApi.getGameUpdates(
                    gameId = gameId,
                    playerId = playerId,
                    afterActionIndex = lastSeenActionIndex,
                )
                if (update.actions.isNotEmpty()) {
                    lastSeenActionIndex = update.actions.maxOf { action -> action.actionIndex }
                    listener.update(update)
                }
                delay(pollingIntervalMs.milliseconds)
            }
        }
        return EventSubscription { job.cancel() }
    }
}

package com.lithylabs.allies.remote

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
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
                val newSteps = gameApi.getEvents(
                    gameId = gameId,
                    playerId = playerId,
                    afterActionIndex = lastSeenActionIndex,
                )
                if (newSteps.isNotEmpty()) {
                    lastSeenActionIndex = newSteps.maxOf { step -> step.action.actionIndex }
                    listener.update(
                        PlayerGameUpdate(
                            playerId = playerId,
                            steps = newSteps,
                        )
                    )
                }
                delay(pollingIntervalMs.milliseconds)
            }
        }
        return EventSubscription { job.cancel() }
    }
}

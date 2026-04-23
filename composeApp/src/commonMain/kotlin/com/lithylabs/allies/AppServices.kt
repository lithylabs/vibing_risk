package com.lithylabs.allies

import com.lithylabs.allies.local.*
import com.lithylabs.allies.remote.*
import com.lithylabs.allies.shared.service.*

class AppServices(
    internal val clientEventBus: ClientEventBus,
    val gameApi: GameApi,
)

fun createAppServices(
    clientEventBus: ClientEventBus? = null,
    gameApi: GameApi? = null,
): AppServices {
    val localEventBus = LocalEventBus()
    val resolvedClientEventBus = clientEventBus ?: localEventBus
    return AppServices(
        clientEventBus = resolvedClientEventBus,
        gameApi = gameApi ?: createSimulatedGameApi(localEventBus),
    )
}

private fun createSimulatedGameApi(
    serverEventBus: ServerEventBus,
): GameApi = SimulatedGameApi(
    lambda = SimulatedGameServiceLambda(
        serverEventBus = serverEventBus,
    )
)

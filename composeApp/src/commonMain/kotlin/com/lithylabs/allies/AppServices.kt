package com.lithylabs.allies

import com.lithylabs.allies.local.*
import com.lithylabs.allies.remote.*
import com.lithylabs.allies.shared.service.*

class AppServices(
    internal val updateHub: UpdateSubscriptionHub,
    val gameApi: GameApi,
)

fun createAppServices(
    updateHub: UpdateSubscriptionHub? = null,
    gameApi: GameApi? = null,
): AppServices {
    val resolvedUpdateHub = updateHub ?: LocalUpdateSubscriptionHub()
    return AppServices(
        updateHub = resolvedUpdateHub,
        gameApi = gameApi ?: createSimulatedGameApi(resolvedUpdateHub),
    )
}

private fun createSimulatedGameApi(
    updateHub: UpdateSubscriptionHub,
): GameApi = SimulatedGameApi(
    lambda = SimulatedGameServiceLambda(
        updateSubscriptionHub = updateHub,
    )
)

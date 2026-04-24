package com.lithylabs.allies

import com.lithylabs.allies.remote.*
import com.lithylabs.allies.shared.service.*

class AppServices(
    internal val clientEventBus: ClientEventBus,
    val gameApi: GameApi,
)

fun createAppServices(
    clientEventBus: ClientEventBus? = null,
    gameApi: GameApi? = null,
    composeConfig: ComposeConfig = defaultComposeConfig(),
): AppServices {
    val resolvedGameApi = gameApi ?: HttpGameApi(baseUrl = composeConfig.gameApiBaseUrl)
    val resolvedClientEventBus = clientEventBus ?: PollingClientEventBus(
        gameApi = resolvedGameApi,
    )
    return AppServices(
        clientEventBus = resolvedClientEventBus,
        gameApi = resolvedGameApi,
    )
}

package com.lithylabs.allies.compose.screens.app

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.*
import com.lithylabs.allies.*
import com.lithylabs.allies.compose.screens.game.*
import com.lithylabs.allies.compose.screens.home.*
import com.lithylabs.allies.local.*

/**
 * Top-level application entry point.
 *
 * `App` is responsible for initializing app-scoped services and state, then
 * routing between high-level screens. Screen-specific UI flow, such as the
 * home-screen login dialog, should stay inside the corresponding screen.
 */
@Composable
fun App(
    appServices: AppServices,
) {
    MaterialTheme {
        val navController = viewModel { AppNavController() }
        val appContext = remember(appServices, navController) {
            AppContext(
                localPlayerId = 0,
                navController = navController,
                localClientGameService = LocalClientGameService(),
                remoteClientGameService = RemoteClientGameService(
                    clientEventBus = appServices.clientEventBus,
                    gameApi = appServices.gameApi,
                ),
            )
        }
        CompositionLocalProvider(LocalAppContext provides appContext) {
            val currentGame = appContext.navController.currentGame
            if (currentGame == null) {
                HomeRoute()
            } else {
                GameRoute(
                    clientGameService = currentGame.clientGameService,
                    gameId = currentGame.gameId,
                    playerIds = currentGame.playerIds,
                )
            }
        }
    }
}

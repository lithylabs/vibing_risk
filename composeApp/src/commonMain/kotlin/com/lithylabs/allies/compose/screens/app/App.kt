package com.lithylabs.allies.compose.screens.app

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.*
import com.lithylabs.allies.*
import com.lithylabs.allies.compose.screens.game.*
import com.lithylabs.allies.compose.screens.home.*
import com.lithylabs.allies.compose.screens.localsetup.*
import com.lithylabs.allies.compose.screens.remotesetup.*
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
        val remoteGameClient = remember(appServices) {
            RemoteGameClient(
                clientEventBus = appServices.clientEventBus,
                gameApi = appServices.gameApi,
            )
        }
        val playerViewModel = viewModel {
            PlayerViewModel(
                remoteGameClient = remoteGameClient,
            )
        }
        val appContext = remember(appServices, navController, playerViewModel, remoteGameClient) {
            AppContext(
                localPlayerId = "0",
                navController = navController,
                playerViewModel = playerViewModel,
                localGameClient = LocalGameClient(),
                remoteGameClient = remoteGameClient,
            )
        }
        CompositionLocalProvider(LocalAppContext provides appContext) {
            when (val screen = appContext.navController.currentScreen) {
                AppScreen.Home -> HomeRoute()
                AppScreen.LocalSetup -> LocalSetupRoute()
                AppScreen.RemoteSetup -> RemoteSetupRoute()
                is AppScreen.Game -> {
                    GameRoute(
                        gameClient = screen.state.gameClient,
                        gameId = screen.state.gameId,
                        playerIds = screen.state.playerIds,
                    )
                }
            }
        }
    }
}

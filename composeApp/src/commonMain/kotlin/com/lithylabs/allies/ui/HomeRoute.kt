package com.lithylabs.allies.ui

import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.*

@Composable
internal fun HomeRoute(
    onStartLocal: (Int) -> Unit,
    onStartRemote: (Int, Int) -> Unit,
) {
    val appContext = LocalAppContext.current
    val homeController = viewModel {
        HomeController(appContext.remoteClientGameService)
    }
    val playerCount by homeController.playerCount.collectAsState()
    val loginUiState by homeController.loginUiState.collectAsState()

    HomeScreen(
        playerCount = playerCount,
        loginUiState = loginUiState,
        onPlayerCountChange = homeController::setPlayerCount,
        onLogin = homeController::login,
        onStartLocal = {
            onStartLocal(playerCount)
        },
        onStartRemote = {
            val playerId = loginUiState.playerId
            if (playerId != null) {
                onStartRemote(playerId, playerCount)
            }
        },
    )
}

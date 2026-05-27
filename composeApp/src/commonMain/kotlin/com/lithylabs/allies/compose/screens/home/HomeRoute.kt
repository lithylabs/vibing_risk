package com.lithylabs.allies.compose.screens.home

import androidx.compose.runtime.*
import com.lithylabs.allies.compose.screens.app.*

@Composable
internal fun HomeRoute(
) {
    val appContext = LocalAppContext.current
    val loginUiState by appContext.playerViewModel.loginUiState.collectAsState()

    HomeScreen(
        loginUiState = loginUiState,
        onLogin = appContext.playerViewModel::login,
        onPlay = appContext.navController::navLocalSetup,
        onPlayRemote = appContext.navController::navRemoteSetup,
    )
}

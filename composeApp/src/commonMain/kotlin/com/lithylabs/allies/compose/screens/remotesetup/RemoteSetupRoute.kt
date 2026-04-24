package com.lithylabs.allies.compose.screens.remotesetup

import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.*
import com.lithylabs.allies.compose.screens.app.*

@Composable
internal fun RemoteSetupRoute(
) {
    val appContext = LocalAppContext.current
    val loginUiState by appContext.playerViewModel.loginUiState.collectAsState()
    val remoteSetupViewModel = viewModel(key = "remoteSetup:${loginUiState.playerId}") {
        RemoteSetupViewModel(
            playerId = loginUiState.playerId,
            navController = appContext.navController,
            remoteClientGameService = appContext.remoteClientGameService,
        )
    }

    RemoteSetupScreen(
        loginUiState = loginUiState,
        onBack = appContext.navController::navHome,
        onStart = remoteSetupViewModel::startRemote,
    )
}

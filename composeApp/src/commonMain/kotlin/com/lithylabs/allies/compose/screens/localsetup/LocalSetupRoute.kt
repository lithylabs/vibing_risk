package com.lithylabs.allies.compose.screens.localsetup

import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.*
import com.lithylabs.allies.compose.screens.app.*

@Composable
internal fun LocalSetupRoute(
) {
    val appContext = LocalAppContext.current
    val localSetupViewModel = viewModel {
        LocalSetupViewModel(
            localPlayerId = appContext.localPlayerId,
            navController = appContext.navController,
            localClientGameService = appContext.localClientGameService,
        )
    }

    LocalSetupScreen(
        playerCount = localSetupViewModel.playerCount.collectAsState().value,
        onBack = appContext.navController::navHome,
        onPlayerCountChange = localSetupViewModel::setPlayerCount,
        onStart = localSetupViewModel::startLocal,
    )
}

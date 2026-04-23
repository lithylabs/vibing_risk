package com.lithylabs.allies.ui

import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.*

@Composable
internal fun HomeRoute(
) {
    val appContext = LocalAppContext.current
    val homeController = viewModel {
        HomeController(
            localPlayerId = appContext.localPlayerId,
            navController = appContext.navController,
            localClientGameService = appContext.localClientGameService,
            remoteClientGameService = appContext.remoteClientGameService,
        )
    }

    HomeScreen(homeController = homeController)
}

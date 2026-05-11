package com.lithylabs.allies.compose.screens.app

import androidx.compose.runtime.*
import com.lithylabs.allies.local.*

data class AppContext(
    val localPlayerId: String,
    val navController: AppNavController,
    val playerViewModel: PlayerViewModel,
    val localGameClient: LocalGameClient,
    val remoteGameClient: RemoteGameClient,
)

val LocalAppContext = staticCompositionLocalOf<AppContext> {
    error("AppContext has not been provided.")
}

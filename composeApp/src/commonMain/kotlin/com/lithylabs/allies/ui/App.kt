package com.lithylabs.allies.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.tooling.preview.*
import com.lithylabs.allies.*
import com.lithylabs.allies.local.*

/**
 * Top-level application entry point.
 *
 * `App` is responsible for initializing app-scoped services and state, then
 * routing between high-level screens. Screen-specific UI flow, such as the
 * home-screen login dialog, should stay inside the corresponding screen.
 */
@Composable
@Preview
fun App() {
    MaterialTheme {
        val appContext = remember {
            AppContext(
                localPlayerId = 0,
                localClientGameService = LocalClientGameService(),
                remoteClientGameService = RemoteClientGameService(),
            )
        }
        var clientGameService by remember { mutableStateOf<ClientGameService?>(null) }
        var screen by remember { mutableStateOf(AppScreen.HOME) }
        var playbackSpeed by remember { mutableStateOf(PlaybackSpeed.Normal) }
        var currentGameId by remember { mutableStateOf<String?>(null) }
        var currentPlayerIds by remember { mutableStateOf<List<Int>>(emptyList()) }
        CompositionLocalProvider(LocalAppContext provides appContext) {
            when (screen) {
                AppScreen.HOME -> HomeRoute(
                    onStartLocal = { playerCount ->
                        clientGameService = appContext.localClientGameService
                        val aiCount = (playerCount - 1).coerceAtLeast(0)
                        currentGameId = appContext.localClientGameService.createGame(
                            playerId = appContext.localPlayerId,
                            numberAis = aiCount,
                        )
                        currentPlayerIds = listOf(appContext.localPlayerId)
                        screen = AppScreen.GAME
                    },
                    onStartRemote = { playerId, playerCount ->
                        clientGameService = appContext.remoteClientGameService
                        val aiCount = (playerCount - 1).coerceAtLeast(1)
                        currentGameId = appContext.remoteClientGameService.createGame(
                            playerId = playerId,
                            numberAis = aiCount,
                        )
                        currentPlayerIds = listOf(playerId)
                        screen = AppScreen.GAME
                    },
                )
                AppScreen.GAME -> GameRoute(
                    clientGameService = clientGameService ?: return@CompositionLocalProvider,
                    gameId = currentGameId ?: return@CompositionLocalProvider,
                    playerIds = currentPlayerIds,
                    playbackSpeed = playbackSpeed,
                    onPlaybackSpeedChange = { playbackSpeed = it },
                    onExit = {
                        currentGameId = null
                        currentPlayerIds = emptyList()
                        clientGameService = null
                        screen = AppScreen.HOME
                    },
                )
            }
        }
    }
}

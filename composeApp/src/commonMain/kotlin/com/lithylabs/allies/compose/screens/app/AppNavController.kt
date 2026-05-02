package com.lithylabs.allies.compose.screens.app

import androidx.compose.runtime.*
import androidx.lifecycle.*
import com.lithylabs.allies.*

class AppNavController : ViewModel() {
    var currentScreen by mutableStateOf<AppScreen>(AppScreen.Home)
        private set

    fun navHome() {
        currentScreen = AppScreen.Home
    }

    fun navLocalSetup() {
        currentScreen = AppScreen.LocalSetup
    }

    fun navRemoteSetup() {
        currentScreen = AppScreen.RemoteSetup
    }

    fun navGame(
        clientGameService: ClientGameService,
        gameId: String,
        playerIds: List<String>,
    ) {
        currentScreen = AppScreen.Game(
            GameNavigationState(
                clientGameService = clientGameService,
                gameId = gameId,
                playerIds = playerIds,
            )
        )
    }
}

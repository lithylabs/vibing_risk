package com.lithylabs.allies.compose.screens.app

import androidx.compose.runtime.*
import androidx.lifecycle.*
import com.lithylabs.allies.*

class AppNavController : ViewModel() {
    var currentGame by mutableStateOf<GameNavigationState?>(null)
        private set

    fun navHome() {
        currentGame = null
    }

    fun navGame(
        clientGameService: ClientGameService,
        gameId: String,
        playerIds: List<Int>,
    ) {
        currentGame = GameNavigationState(
            clientGameService = clientGameService,
            gameId = gameId,
            playerIds = playerIds,
        )
    }
}

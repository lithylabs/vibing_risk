package com.lithylabs.allies.compose.screens.app

sealed interface AppScreen {
    data object Home : AppScreen

    data object LocalSetup : AppScreen

    data object RemoteSetup : AppScreen

    data class Game(
        val state: GameNavigationState,
    ) : AppScreen
}

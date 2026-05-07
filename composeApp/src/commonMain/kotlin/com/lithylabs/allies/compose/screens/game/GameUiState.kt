package com.lithylabs.allies.compose.screens.game

data class GameUiState(
    val activeSession: PlayerSessionController? = null,
    val message: GameUiMessage? = null,
)

data class GameUiMessage(
    val title: String,
    val message: String,
    val errorCode: String? = null,
)

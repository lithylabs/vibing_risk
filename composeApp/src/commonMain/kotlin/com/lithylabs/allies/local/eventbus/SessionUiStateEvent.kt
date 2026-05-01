package com.lithylabs.allies.local.eventbus

import com.lithylabs.allies.compose.screens.game.*

data class SessionUiStateEvent(
    val playerId: Int,
    val state: PlayerSessionUiState,
) : GameEvent

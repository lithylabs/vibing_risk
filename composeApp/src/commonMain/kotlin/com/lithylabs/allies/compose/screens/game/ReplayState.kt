package com.lithylabs.allies.compose.screens.game

sealed interface ReplayState {
    data object Idle : ReplayState

    data class Ready(
        val playerId: String,
        val fromActionIndex: Int,
        val toActionIndex: Int,
    ) : ReplayState

    data class Replaying(
        val currentActionIndex: Int,
        val toActionIndex: Int,
    ) : ReplayState

    data class ViewingHistory(
        val displayedActionIndex: Int,
        val latestActionIndex: Int,
    ) : ReplayState
}

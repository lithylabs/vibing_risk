package com.lithylabs.allies

sealed interface ReplayState {
    data object Idle : ReplayState

    data class Ready(
        val playerId: Int,
        val fromActionIndex: Int,
        val toActionIndex: Int,
    ) : ReplayState

    data class Replaying(
        val currentActionIndex: Int,
        val toActionIndex: Int,
    ) : ReplayState
}

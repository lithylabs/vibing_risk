package com.lithylabs.allies

sealed interface SwitchOverlayState {
    data class Ready(
        val playerId: Int,
    ) : SwitchOverlayState

    data class PlayerPlaying(
        val playerId: Int,
    ) : SwitchOverlayState
}

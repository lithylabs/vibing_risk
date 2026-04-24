package com.lithylabs.allies.compose.screens.game.hud

sealed interface SwitchOverlayState {
    data class Ready(
        val playerId: Int,
    ) : SwitchOverlayState

    data class PlayerPlaying(
        val playerId: Int,
    ) : SwitchOverlayState

    data class Mismatch(
        val message: String = "Server state differed from the local prediction.",
    ) : SwitchOverlayState
}

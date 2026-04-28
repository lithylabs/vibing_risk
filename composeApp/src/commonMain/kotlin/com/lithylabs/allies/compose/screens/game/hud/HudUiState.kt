package com.lithylabs.allies.compose.screens.game.hud

data class HudUiState(
    val switchOverlayState: SwitchOverlayState?,
    val troopSlider: ClientTroopSlider?,
    val isActionListMinimized: Boolean = false,
)

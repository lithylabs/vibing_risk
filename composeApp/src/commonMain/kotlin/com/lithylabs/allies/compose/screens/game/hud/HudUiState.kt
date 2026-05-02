package com.lithylabs.allies.compose.screens.game.hud

data class HudUiState(
    val switchOverlayState: SwitchOverlayState?,
    val troopSlider: ClientTroopSlider?,
    val combatOverlay: CombatOverlayState? = null,
    val notificationMessage: String? = null,
    val isActionListMinimized: Boolean = false,
)

sealed interface CombatOverlayState {
    val attackerCountryName: String
    val defenderCountryName: String

    data class Odds(
        override val attackerCountryName: String,
        override val defenderCountryName: String,
        val percentWin: Double,
        val lowAttackerLoss: Double,
        val highAttackerLoss: Double,
        val lowDefenderLoss: Double,
        val highDefenderLoss: Double,
    ) : CombatOverlayState

    data class Result(
        override val attackerCountryName: String,
        override val defenderCountryName: String,
        val attackerWon: Boolean,
        val percentWin: Double,
        val winRoll: Double,
        val lossRoll: Double,
        val attackerLosses: Int,
        val defenderLosses: Int,
    ) : CombatOverlayState
}

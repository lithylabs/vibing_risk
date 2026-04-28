package com.lithylabs.allies.compose.screens.game

import com.lithylabs.allies.*
import com.lithylabs.allies.compose.screens.game.hud.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.ui.*

data class PlayerSessionUiState(
    val playerId: Int,
    val gameView: GameView,
    val currentState: GameView,
    val steps: List<GameViewStep>,
    val isActive: Boolean,
    val mode: ClientMode,
    val uiState: UiState,
    val troopSlider: ClientTroopSlider?,
    val replayState: ReplayState = ReplayState.Idle,
    val isActionPending: Boolean = false,
) {
    val actions: List<GameAction>
        get() = steps.map(GameViewStep::action)

    val inputEnabled: Boolean =
        !isActionPending &&
            isActive &&
        replayState == ReplayState.Idle &&
            gameView.playerById.getValue(currentState.playerId).playerType == PlayerType.Human &&
            mode == ClientMode.Playing
}

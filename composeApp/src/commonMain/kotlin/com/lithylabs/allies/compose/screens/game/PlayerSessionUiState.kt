package com.lithylabs.allies.compose.screens.game

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

data class PlayerSessionUiState(
    val playerId: Int,
    val mapConfig: MapConfig,
    val gameView: GameView,
    val currentState: GameView,
    val allActionSteps: List<GameViewStep>,
    val displayedStep: GameViewStep,
    val displayedActionIndex: Int,
    val lastViewedActionIndex: Int,
    val isStepAnimating: Boolean,
    val isAttached: Boolean,
    val playbackSpeed: PlaybackSpeed,
    val mode: ClientMode,
    val replayState: ReplayState = ReplayState.Idle,
    val isActionPending: Boolean = false,
) {
    val inputEnabled: Boolean =
            !isActionPending &&
            isAttached &&
            replayState == ReplayState.Idle &&
            gameView.playerById.getValue(currentState.playerId).controller.isHuman() &&
            mode == ClientMode.Playing
}

package com.lithylabs.allies.compose.screens.game

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

data class PlayerSessionUiState(
    val playerId: String,
    val mapConfig: MapConfig,
    val gameView: GameView,
    val currentState: GameView,
    /**
     * Stable read-only reference to the session-owned action timeline.
     *
     * The backing list is mutable and owned by [PlayerSessionController]. UI code must treat this
     * as read-only. The reference is intentionally reused so long histories are not copied into
     * every state emission; timeline changes are published through [latestActionIndex] and
     * [resetActionIndex].
     */
    val allStepsReference: List<GameViewStep>,
    val displayedStep: GameViewStep,
    val latestActionIndex: Int,
    val lastViewedActionIndex: Int,
    val resetActionIndex: Int? = null,
    val isStepAnimating: Boolean,
    val isAttached: Boolean,
    val playbackSpeed: PlaybackSpeed,
    val mode: ClientMode,
    val replayState: ReplayState = ReplayState.Idle,
    val isActionPending: Boolean = false,
) {
    val displayedActionIndex: Int =
        displayedStep.action.actionIndex

    val inputEnabled: Boolean =
            !isActionPending &&
            isAttached &&
            replayState == ReplayState.Idle &&
            gameView.playerById.getValue(currentState.playerId).controller.isHuman() &&
            mode == ClientMode.Playing
}

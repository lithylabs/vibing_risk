package com.lithylabs.allies.compose.screens.game

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

data class PlayerSessionUiState(
    val playerId: String,
    val mapConfig: MapConfig,
    val displayedView: GameView,
    /**
     * Stable read-only reference to the client-owned action timeline.
     *
     * The backing list is mutable and owned by [GameClient]. UI code must treat this
     * as read-only. The reference is intentionally reused so long histories are not copied into
     * every state emission; timeline changes are published through [latestActionIndex] and
     * [viewsChangedVersion].
     */
    val allActionsReference: List<GameAction>,
    val displayedActionIndex: Int,
    val latestActionIndex: Int,
    val lastViewedActionIndex: Int,
    val viewsChangedVersion: Int,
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
            displayedView.playerById[displayedView.playerId]?.controller?.isHuman() == true &&
            mode == ClientMode.Playing
}

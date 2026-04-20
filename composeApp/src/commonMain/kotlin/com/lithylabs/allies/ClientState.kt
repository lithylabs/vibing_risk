package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.view.*

data class ClientState(
    val playerId: Int,
    val gameView: GameView,
    val steps: List<GameViewStep>,
    val currentState: GameView,
    val mode: ClientMode,
    val uiState: UiState,
    val troopSlider: ClientTroopSlider?,
    val replayState: ReplayState = ReplayState.Idle,
) {
    val actions: List<GameAction>
        get() = steps.map(GameViewStep::action)

    val inputEnabled: Boolean =
        replayState == ReplayState.Idle &&
            gameView.playerById.getValue(currentState.playerId).playerType == PlayerType.Human &&
            mode == ClientMode.Playing
}

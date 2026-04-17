package com.lithylabs.allies

import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.host.store.*
import com.lithylabs.allies.shared.game.logic.*
import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.view.*
import kotlinx.coroutines.flow.*

class GameSession(
    val playerId: Int,
    private val submitActionToGame: (GameAction) -> GameActionResult,
    initialGameState: GameState,
    initialActions: List<GameAction>,
) {
    private val _actions = MutableStateFlow(initialActions)
    private val _gameView = MutableStateFlow(initialGameState.toView(playerId))
    private var visualUpdatesPaused = false
    private var latestActions = initialActions
    private var latestGameState = initialGameState

    val actions: StateFlow<List<GameAction>> = _actions.asStateFlow()
    val gameView: StateFlow<GameView> = _gameView.asStateFlow()
    var lastSeenActionIndex: Int = initialActions.lastOrNull()?.actionIndex ?: -1
        private set
    val visibleActionIndex: Int
        get() = _actions.value.lastOrNull()?.actionIndex ?: -1
    val latestActionIndex: Int
        get() = latestActions.lastOrNull()?.actionIndex ?: -1

    fun submitAction(action: GameAction): GameActionResult =
        submitActionToGame(action)

    fun markSeen(actionIndex: Int) {
        lastSeenActionIndex = maxOf(lastSeenActionIndex, actionIndex)
    }

    fun receiveGameUpdate(game: StoredGame) {
        latestActions = game.actions
        latestGameState = game.gameState
    }

    fun pauseVisualUpdates() {
        visualUpdatesPaused = true
    }

    fun resumeVisualUpdates() {
        visualUpdatesPaused = false
    }

    fun showLatest(markSeen: Boolean) {
        if (visualUpdatesPaused) return

        showThrough(latestActionIndex)
        if (markSeen) {
            markSeen(latestActionIndex)
        }
    }

    fun hasUnseenActions(): Boolean =
        visibleActionIndex < latestActionIndex

    fun advanceVisibleAction(): Int? {
        if (!hasUnseenActions()) {
            return null
        }

        val nextActionIndex = visibleActionIndex + 1
        showThrough(nextActionIndex)
        return nextActionIndex
    }

    private fun showThrough(actionIndex: Int) {
        val visibleActions = latestActions.filter { action -> action.actionIndex <= actionIndex }
        _gameView.value = if (actionIndex >= latestActionIndex) {
            latestGameState.toView(playerId)
        } else {
            GameLogic.projectActions(visibleActions).toView(playerId)
        }
        _actions.value = visibleActions
    }
}

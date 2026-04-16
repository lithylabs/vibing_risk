package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.flow.*

class GameSession(
    val playerId: Int,
    private val submitActionToGame: (GameAction) -> GameActionResult,
    initialActions: List<GameAction>,
) {
    private val _actions = MutableStateFlow(initialActions)
    private var visualUpdatesPaused = false
    private var pendingActions: List<GameAction>? = null

    val actions: StateFlow<List<GameAction>> = _actions.asStateFlow()
    var lastSeenActionIndex: Int = initialActions.lastOrNull()?.actionIndex ?: -1
        private set

    fun submitAction(action: GameAction): GameActionResult =
        submitActionToGame(action)

    fun markSeen(actionIndex: Int) {
        lastSeenActionIndex = maxOf(lastSeenActionIndex, actionIndex)
    }

    fun receiveGameUpdate(game: StoredGame) {
        if (visualUpdatesPaused) {
            pendingActions = game.actions
            return
        }
        _actions.value = game.actions
    }

    fun pauseVisualUpdates() {
        visualUpdatesPaused = true
        pendingActions = null
    }

    fun resumeVisualUpdates() {
        visualUpdatesPaused = false
        pendingActions?.let { actions -> _actions.value = actions }
        pendingActions = null
    }
}

package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.flow.*

internal class PlayerGameSession(
    override val playerId: Int,
    private val submitActionToGame: (GameAction) -> GameActionResult,
    initialActions: List<GameAction>,
) : GameSession, GameUpdateSink {
    private val _actions = MutableStateFlow(initialActions)
    private var visualUpdatesPaused = false
    private var pendingActions: List<GameAction>? = null
    override val actions: StateFlow<List<GameAction>> = _actions.asStateFlow()
    override var lastSeenActionIndex: Int = initialActions.lastOrNull()?.actionIndex ?: -1
        private set

    override fun submitAction(action: GameAction): GameActionResult =
        submitActionToGame(action)

    override fun markSeen(actionIndex: Int) {
        lastSeenActionIndex = maxOf(lastSeenActionIndex, actionIndex)
    }

    override fun receiveGameUpdate(game: StoredGame, newActions: List<GameAction>) {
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

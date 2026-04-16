package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.flow.*

internal class PlayerGameSession(
    override val playerId: Int,
    private val submitActionToGame: (GameAction) -> GameActionResult,
    initialActions: List<GameAction>,
) : GameSession, GameUpdateSink {
    private val _actions = MutableStateFlow(initialActions)
    override val actions: StateFlow<List<GameAction>> = _actions.asStateFlow()
    override var lastSeenActionIndex: Int = initialActions.lastOrNull()?.actionIndex ?: -1
        private set

    override fun submitAction(action: GameAction): GameActionResult =
        submitActionToGame(action)

    override fun markSeen(actionIndex: Int) {
        lastSeenActionIndex = maxOf(lastSeenActionIndex, actionIndex)
    }

    override fun receiveGameUpdate(game: StoredGame, newActions: List<GameAction>) {
        _actions.value = game.actions
    }
}

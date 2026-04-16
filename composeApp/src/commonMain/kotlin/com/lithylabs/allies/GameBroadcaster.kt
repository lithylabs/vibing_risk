package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.flow.*

interface GameBroadcaster {
    fun broadcastGame(game: StoredGame, newActions: List<GameAction>)
}

class StateFlowGameBroadcaster(
    initialActions: List<GameAction>,
) : GameBroadcaster {
    private val _actions = MutableStateFlow(initialActions)
    val actions: StateFlow<List<GameAction>> = _actions.asStateFlow()

    override fun broadcastGame(game: StoredGame, newActions: List<GameAction>) {
        _actions.value = game.actions
    }
}

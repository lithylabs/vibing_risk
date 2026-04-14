package com.lithylabs.allies

import com.lithylabs.allies.game.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

interface GameHost {
    val state: StateFlow<GameState>
    val scope: CoroutineScope

    fun submitAction(action: GameAction): GameActionResult
}

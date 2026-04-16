package com.lithylabs.allies

import com.lithylabs.allies.game.*

internal interface GameUpdateSink {
    fun receiveGameUpdate(game: StoredGame, newActions: List<GameAction>)
}

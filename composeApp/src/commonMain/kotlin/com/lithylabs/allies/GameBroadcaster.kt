package com.lithylabs.allies

import com.lithylabs.allies.game.*

interface GameBroadcaster {
    fun broadcastGame(game: StoredGame, newActions: List<GameAction>)
}

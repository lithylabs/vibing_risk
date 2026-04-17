package com.lithylabs.allies.shared.game.host

import com.lithylabs.allies.shared.game.host.store.*
import com.lithylabs.allies.shared.game.model.*


interface GameBroadcaster {
    fun broadcastGame(game: StoredGame, newActions: List<GameAction>)
}

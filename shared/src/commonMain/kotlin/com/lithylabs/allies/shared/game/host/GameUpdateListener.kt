package com.lithylabs.allies.shared.game.host

import com.lithylabs.allies.shared.game.model.view.*

fun interface GameUpdateListener {
    fun receiveGameUpdate(steps: List<GameStep>)
}

package com.lithylabs.allies.shared.game.host

import com.lithylabs.allies.shared.game.service.*

fun interface UpdateListener {
    fun receive(message: UpdateMessage)
}

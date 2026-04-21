package com.lithylabs.allies.shared.game.host

import com.lithylabs.allies.shared.service.*

fun interface UpdateListener {
    fun receive(message: UpdateMessage)
}

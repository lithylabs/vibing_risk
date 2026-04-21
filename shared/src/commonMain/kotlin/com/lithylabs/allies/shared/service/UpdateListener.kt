package com.lithylabs.allies.shared.service

fun interface UpdateListener {
    fun receive(message: UpdateMessage)
}

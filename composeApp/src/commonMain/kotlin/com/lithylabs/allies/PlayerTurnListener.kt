package com.lithylabs.allies

fun interface PlayerTurnListener {
    fun onTurnChanged(playerId: Int)
}

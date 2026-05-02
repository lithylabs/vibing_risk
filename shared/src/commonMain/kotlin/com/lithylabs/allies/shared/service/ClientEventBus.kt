package com.lithylabs.allies.shared.service

interface ClientEventBus {
    fun subscribeToGame(
        gameId: String,
        playerId: String,
        afterActionIndex: Int,
        listener: PlayerGameUpdateListener,
    ): EventSubscription
}

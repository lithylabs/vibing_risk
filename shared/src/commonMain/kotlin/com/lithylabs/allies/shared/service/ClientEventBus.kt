package com.lithylabs.allies.shared.service

interface ClientEventBus {
    fun subscribeToGame(
        gameId: String,
        playerId: Int,
        afterActionIndex: Int,
        listener: PlayerGameUpdateListener,
    ): EventSubscription
}

package com.lithylabs.allies.shared.game.service

import com.lithylabs.allies.shared.game.host.*

interface UpdateSubscriptionHub {
    fun registerConnection(connectionId: String, listener: UpdateListener)
    fun unregisterConnection(connectionId: String, listener: UpdateListener)
    fun subscribeToGame(connectionId: String, gameId: String, playerId: Int)
    fun unsubscribeFromGame(connectionId: String, gameId: String)
    fun subscribedPlayerIds(gameId: String): Set<Int>
    fun sendToGameSubscribers(gameId: String, updates: List<PlayerGameUpdate>)
}
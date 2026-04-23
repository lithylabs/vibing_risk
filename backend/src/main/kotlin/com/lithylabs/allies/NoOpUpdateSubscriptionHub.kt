package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.service.*

class NoOpUpdateSubscriptionHub : UpdateSubscriptionHub {
    override fun registerConnection(connectionId: String, listener: UpdateListener) = Unit

    override fun unregisterConnection(connectionId: String, listener: UpdateListener) = Unit

    override fun subscribeToGame(connectionId: String, gameId: String, playerId: Int) = Unit

    override fun unsubscribeFromGame(connectionId: String, gameId: String) = Unit

    override fun subscribedPlayerIds(gameId: String): Set<Int> = emptySet()

    override fun sendToGameSubscribers(gameId: String, updates: List<PlayerGameUpdate>) = Unit
}

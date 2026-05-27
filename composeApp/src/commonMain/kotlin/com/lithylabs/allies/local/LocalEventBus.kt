package com.lithylabs.allies.local

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.service.*

class LocalEventBus : ClientEventBus, ServerEventBus {
    private val subscriptionsByGameId = mutableMapOf<String, MutableMap<String, MutableSet<PlayerGameUpdateListener>>>()

    override fun subscribeToGame(
        gameId: String,
        playerId: String,
        afterActionIndex: Int,
        listener: PlayerGameUpdateListener,
    ): EventSubscription {
        subscriptionsByGameId
            .getOrPut(gameId) { mutableMapOf() }
            .getOrPut(playerId) { linkedSetOf() }
            .add(listener)
        return EventSubscription {
            subscriptionsByGameId[gameId]?.get(playerId)?.remove(listener)
            if (subscriptionsByGameId[gameId]?.get(playerId).isNullOrEmpty()) {
                subscriptionsByGameId[gameId]?.remove(playerId)
            }
            if (subscriptionsByGameId[gameId].isNullOrEmpty()) {
                subscriptionsByGameId.remove(gameId)
            }
        }
    }

    override fun publishToGame(
        gameId: String,
        updates: List<PlayerGameUpdate>,
    ) {
        val subscriptions = subscriptionsByGameId[gameId].orEmpty()
        updates.forEach { update ->
            subscriptions[update.playerId].orEmpty().forEach { listener ->
                listener.update(update)
            }
        }
    }
}

package com.lithylabs.allies.local

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.service.*

class LocalUpdateSubscriptionHub : UpdateSubscriptionHub {
    private val listenersByConnectionId = mutableMapOf<String, MutableSet<UpdateListener>>()
    private val gameSubscriptions = mutableMapOf<String, MutableMap<String, MutableSet<Int>>>()

    override fun registerConnection(connectionId: String, listener: UpdateListener) {
        listenersByConnectionId.getOrPut(connectionId) { linkedSetOf() }.add(listener)
    }

    override fun unregisterConnection(connectionId: String, listener: UpdateListener) {
        listenersByConnectionId[connectionId]?.remove(listener)
        if (listenersByConnectionId[connectionId].isNullOrEmpty()) {
            listenersByConnectionId.remove(connectionId)
        }
    }

    override fun subscribeToGame(connectionId: String, gameId: String, playerId: Int) {
        gameSubscriptions
            .getOrPut(gameId) { mutableMapOf() }
            .getOrPut(connectionId) { linkedSetOf() }
            .add(playerId)
    }

    override fun unsubscribeFromGame(connectionId: String, gameId: String) {
        gameSubscriptions[gameId]?.remove(connectionId)
        if (gameSubscriptions[gameId].isNullOrEmpty()) {
            gameSubscriptions.remove(gameId)
        }
    }

    override fun subscribedPlayerIds(gameId: String): Set<Int> =
        gameSubscriptions[gameId]
            ?.values
            ?.flatten()
            ?.toSet()
            .orEmpty()

    override fun sendToGameSubscribers(gameId: String, updates: List<PlayerGameUpdate>) {
        val connections = gameSubscriptions[gameId].orEmpty()
        updates.forEach { update ->
            connections
                .filterValues { playerIds -> update.playerId in playerIds }
                .keys
                .forEach { connectionId ->
                    listenersByConnectionId[connectionId].orEmpty().forEach { listener ->
                        listener.receive(GameUpdateMessage(update))
                    }
                }
        }
    }
}

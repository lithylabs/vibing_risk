package com.lithylabs.allies

import com.lithylabs.allies.shared.game.host.*

class LocalGameSubscriptionHub : GameSubscriptionHub {
    private val listenersByPlayerId = mutableMapOf<Int, MutableSet<GameUpdateListener>>()

    override fun register(playerId: Int, listener: GameUpdateListener) {
        listenersByPlayerId.getOrPut(playerId) { linkedSetOf() }.add(listener)
    }

    override fun unregister(playerId: Int, listener: GameUpdateListener) {
        val listeners = listenersByPlayerId[playerId] ?: return
        listeners.remove(listener)
        if (listeners.isEmpty()) {
            listenersByPlayerId.remove(playerId)
        }
    }

    override fun subscribedPlayerIds(): Set<Int> =
        listenersByPlayerId.keys

    override fun broadcastGame(updates: List<PlayerGameUpdate>) {
        updates.forEach { update ->
            listenersByPlayerId[update.playerId]?.forEach { listener ->
                listener.receiveGameUpdate(update.steps)
            }
        }
    }
}

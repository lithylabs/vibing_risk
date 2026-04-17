package com.lithylabs.allies.shared.game.host

interface GameSubscriptionHub {
    fun register(playerId: Int, listener: GameUpdateListener)
    fun unregister(playerId: Int, listener: GameUpdateListener)
    fun subscribedPlayerIds(): Set<Int>
    fun broadcastGame(updates: List<PlayerGameUpdate>)
}

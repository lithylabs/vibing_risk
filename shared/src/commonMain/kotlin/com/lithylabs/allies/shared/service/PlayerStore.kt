package com.lithylabs.allies.shared.service

interface PlayerStore {
    fun getPlayer(playerId: String): PlayerEntity?
    fun getPlayerByName(name: String): PlayerEntity?
    fun storePlayer(player: PlayerEntity)
}

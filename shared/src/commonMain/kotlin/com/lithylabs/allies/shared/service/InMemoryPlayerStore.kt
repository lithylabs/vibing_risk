package com.lithylabs.allies.shared.service

class InMemoryPlayerStore : PlayerStore {
    private val playersById = mutableMapOf<String, PlayerEntity>()
    private val playerIdsByNormalizedName = mutableMapOf<String, String>()

    override fun getPlayer(playerId: String): PlayerEntity? = playersById[playerId]

    override fun getPlayerByName(name: String): PlayerEntity? =
        playerIdsByNormalizedName[normalizeName(name)]?.let(playersById::get)

    override fun storePlayer(player: PlayerEntity) {
        playersById[player.id] = player
        playerIdsByNormalizedName[normalizeName(player.name)] = player.id
    }

    private fun normalizeName(name: String): String = name.trim().lowercase()
}

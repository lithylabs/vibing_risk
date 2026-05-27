package com.lithylabs.allies.shared.service

class LoginMgr(
    private val playerStore: PlayerStore,
    private val newPlayerId: () -> String,
) {
    fun login(username: String): String {
        val trimmedUsername = username.trim()
        if (trimmedUsername.isBlank()) {
            ErrorCode.USERNAME_BLANK.raise()
        }
        playerStore.getPlayerByName(trimmedUsername)?.let { existingPlayer ->
            return existingPlayer.id
        }
        return PlayerEntity(
            id = newPlayerId(),
            name = trimmedUsername,
        ).also(playerStore::storePlayer).id
    }

    fun player(playerId: String): GameSetupPlayer? =
        playerStore.getPlayer(playerId)?.let { player ->
            GameSetupPlayer(
                id = player.id,
                name = player.name,
            )
        }
}

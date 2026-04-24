package com.lithylabs.allies.shared.service

import kotlin.random.*

class LoginMgr(
    private val random: Random = Random.Default,
) {
    private val playerIdByUsername = mutableMapOf<String, Int>()
    private val usernameByPlayerId = mutableMapOf<Int, String>()
    private val usedPlayerIds = mutableSetOf<Int>()

    fun login(username: String): Int {
        require(username.isNotBlank()) { "Username must not be blank." }
        return playerIdByUsername.getOrPut(username) {
            generatePlayerId().also { playerId ->
                usernameByPlayerId[playerId] = username
            }
        }
    }

    fun player(playerId: Int): GameSetupPlayer? =
        usernameByPlayerId[playerId]?.let { username ->
            GameSetupPlayer(
                id = playerId,
                name = username,
            )
        }

    private fun generatePlayerId(): Int {
        while (true) {
            val candidate = random.nextInt(1000, 10_000)
            if (usedPlayerIds.add(candidate)) {
                return candidate
            }
        }
    }
}

package com.lithylabs.allies.local

import com.lithylabs.allies.shared.game.host.store.*

class InMemoryGameStore(
) : GameStore {
    private val games = mutableMapOf<String, StoredGame>()

    override fun getGame(gameId: String): StoredGame =
        games[gameId] ?: error("Game $gameId was not found.")

    override fun storeGame(game: StoredGame) {
        games[game.id] = game
    }
}
package com.lithylabs.allies

import com.lithylabs.allies.shared.game.host.store.*

class InMemoryGameStore(
    initialGame: StoredGame,
) : GameStore {
    private val games = mutableMapOf(initialGame.id to initialGame)

    override fun getGame(gameId: String): StoredGame =
        games[gameId] ?: error("Game $gameId was not found.")

    override fun storeGame(game: StoredGame) {
        games[game.id] = game
    }
}

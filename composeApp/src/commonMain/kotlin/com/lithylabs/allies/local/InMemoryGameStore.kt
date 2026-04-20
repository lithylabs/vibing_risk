package com.lithylabs.allies.local

import com.lithylabs.allies.shared.game.host.store.*

class InMemoryGameStore(
) : GameStore {
    private val games = mutableMapOf<String, GameEntity>()

    override fun getGame(gameId: String): GameEntity =
        games[gameId] ?: error("Game $gameId was not found.")

    override fun storeGame(game: GameEntity) {
        games[game.id] = game
    }
}

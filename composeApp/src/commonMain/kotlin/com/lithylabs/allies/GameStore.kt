package com.lithylabs.allies

interface GameStore {
    fun getGame(gameId: String): StoredGame

    fun storeGame(game: StoredGame)
}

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

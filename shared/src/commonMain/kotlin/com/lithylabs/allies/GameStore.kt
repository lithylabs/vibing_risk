package com.lithylabs.allies

interface GameStore {
    fun getGame(gameId: String): StoredGame

    fun storeGame(game: StoredGame)
}

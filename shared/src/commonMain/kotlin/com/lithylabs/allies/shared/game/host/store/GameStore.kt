package com.lithylabs.allies.shared.game.host.store

interface GameStore {
    fun getGame(gameId: String): StoredGame

    fun storeGame(game: StoredGame)
}

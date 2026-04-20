package com.lithylabs.allies.shared.game.host.store

interface GameStore {
    fun getGame(gameId: String): GameEntity

    fun storeGame(game: GameEntity)
}

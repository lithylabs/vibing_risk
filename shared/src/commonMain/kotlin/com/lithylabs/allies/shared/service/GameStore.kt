package com.lithylabs.allies.shared.service

interface GameStore {
    fun getGame(gameId: String): GameEntity

    fun storeGame(game: GameEntity)
}

package com.lithylabs.allies.shared.service

interface GameStore {
    fun getGame(gameId: String): GameEntity

    fun getSteps(gameId: String): List<GameStepEntity>

    fun createGame(
        game: GameEntity,
        steps: List<GameStepEntity>,
    )

    fun appendSteps(
        gameId: String,
        steps: List<GameStepEntity>,
    )

    fun updateGame(game: GameEntity)
}

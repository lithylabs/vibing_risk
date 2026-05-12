package com.lithylabs.allies.shared.service

interface GameStore {
    fun getGame(gameId: String): GameEntity

    fun getSteps(gameId: String): List<GameStepEntity>

    fun getStepsAfter(
        gameId: String,
        afterActionIndex: Int,
    ): List<GameStepEntity>

    fun getLatestStep(gameId: String): GameStepEntity?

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

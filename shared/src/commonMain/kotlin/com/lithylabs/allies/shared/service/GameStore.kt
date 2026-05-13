package com.lithylabs.allies.shared.service

interface GameStore {
    fun getGame(gameId: String): GameEntity

    fun getActions(gameId: String): List<GameActionEntity>

    fun getActionsAfter(
        gameId: String,
        afterActionIndex: Int,
    ): List<GameActionEntity>

    fun getLatestAction(gameId: String): GameActionEntity?

    fun createGame(
        game: GameEntity,
        actions: List<GameActionEntity>,
    )

    fun saveProgress(
        expectedLastActionIndex: Int,
        game: GameEntity,
        actions: List<GameActionEntity>,
    )
}

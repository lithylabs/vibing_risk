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

    fun appendActions(
        gameId: String,
        actions: List<GameActionEntity>,
    )

    fun updateGame(game: GameEntity)
}

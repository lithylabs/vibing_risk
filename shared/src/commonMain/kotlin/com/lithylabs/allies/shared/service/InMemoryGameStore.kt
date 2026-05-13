package com.lithylabs.allies.shared.service

class InMemoryGameStore : GameStore {
    private val games = mutableMapOf<String, GameEntity>()
    private val gameActions = mutableMapOf<String, MutableList<GameActionEntity>>()

    override fun getGame(gameId: String): GameEntity =
        games[gameId] ?: ErrorCode.GAME_NOT_FOUND.raise("gameId" to gameId)

    override fun getActions(gameId: String): List<GameActionEntity> =
        gameActions[gameId].orEmpty().sortedBy(GameActionEntity::actionIndex)

    override fun getActionsAfter(
        gameId: String,
        afterActionIndex: Int,
    ): List<GameActionEntity> =
        getActions(gameId).filter { action -> action.actionIndex > afterActionIndex }

    override fun getLatestAction(gameId: String): GameActionEntity? =
        gameActions[gameId].orEmpty().maxByOrNull(GameActionEntity::actionIndex)

    override fun createGame(
        game: GameEntity,
        actions: List<GameActionEntity>,
    ) {
        games[game.id] = game
        gameActions[game.id] = actions.sortedBy(GameActionEntity::actionIndex).toMutableList()
    }

    override fun appendActions(
        gameId: String,
        actions: List<GameActionEntity>,
    ) {
        val existingActions = gameActions.getOrPut(gameId) { mutableListOf() }
        existingActions += actions
        existingActions.sortBy(GameActionEntity::actionIndex)
    }

    override fun updateGame(game: GameEntity) {
        if (!games.containsKey(game.id)) {
            ErrorCode.GAME_NOT_FOUND.raise("gameId" to game.id)
        }
        games[game.id] = game
    }
}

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

    override fun saveProgress(
        expectedLastActionIndex: Int,
        game: GameEntity,
        actions: List<GameActionEntity>,
    ) {
        val existingGame = getGame(game.id)
        if (existingGame.lastActionIndex != expectedLastActionIndex) {
            ErrorCode.GAME_PROGRESS_CONFLICT.raise(
                "gameId" to game.id,
                "actionIndex" to actions.firstOrNull()?.actionIndex,
            )
        }
        actions.forEach { action ->
            if (action.gameId != game.id) {
                ErrorCode.ACTION_GAME_MISMATCH.raise(
                    "actionGameId" to action.gameId,
                    "gameId" to game.id,
                )
            }
        }
        val existingActions = gameActions.getOrPut(game.id) { mutableListOf() }
        actions.forEach { action ->
            if (existingActions.any { existing -> existing.actionIndex == action.actionIndex }) {
                ErrorCode.GAME_PROGRESS_CONFLICT.raise(
                    "gameId" to game.id,
                    "actionIndex" to action.actionIndex,
                )
            }
        }
        existingActions += actions
        existingActions.sortBy(GameActionEntity::actionIndex)
        games[game.id] = game
    }
}

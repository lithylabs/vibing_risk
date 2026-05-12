package com.lithylabs.allies.shared.service

class InMemoryGameStore : GameStore {
    private val games = mutableMapOf<String, GameEntity>()
    private val gameSteps = mutableMapOf<String, MutableList<GameStepEntity>>()

    override fun getGame(gameId: String): GameEntity =
        games[gameId] ?: ErrorCode.GAME_NOT_FOUND.raise("gameId" to gameId)

    override fun getSteps(gameId: String): List<GameStepEntity> =
        gameSteps[gameId].orEmpty().sortedBy(GameStepEntity::actionIndex)

    override fun getStepsAfter(
        gameId: String,
        afterActionIndex: Int,
    ): List<GameStepEntity> =
        getSteps(gameId).filter { step -> step.actionIndex > afterActionIndex }

    override fun getLatestStep(gameId: String): GameStepEntity? =
        gameSteps[gameId].orEmpty().maxByOrNull(GameStepEntity::actionIndex)

    override fun createGame(
        game: GameEntity,
        steps: List<GameStepEntity>,
    ) {
        games[game.id] = game
        gameSteps[game.id] = steps.sortedBy(GameStepEntity::actionIndex).toMutableList()
    }

    override fun appendSteps(
        gameId: String,
        steps: List<GameStepEntity>,
    ) {
        val existingSteps = gameSteps.getOrPut(gameId) { mutableListOf() }
        existingSteps += steps
        existingSteps.sortBy(GameStepEntity::actionIndex)
    }

    override fun updateGame(game: GameEntity) {
        if (!games.containsKey(game.id)) {
            ErrorCode.GAME_NOT_FOUND.raise("gameId" to game.id)
        }
        games[game.id] = game
    }
}

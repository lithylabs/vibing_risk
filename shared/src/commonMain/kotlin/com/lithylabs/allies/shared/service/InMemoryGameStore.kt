package com.lithylabs.allies.shared.service

class InMemoryGameStore : GameStore {
    private val games = mutableMapOf<String, GameEntity>()
    private val gameSteps = mutableMapOf<String, MutableList<GameStepEntity>>()

    override fun getGame(gameId: String): GameEntity =
        games[gameId] ?: error("Game $gameId was not found.")

    override fun getSteps(gameId: String): List<GameStepEntity> =
        gameSteps[gameId].orEmpty().sortedBy(GameStepEntity::actionIndex)

    override fun getStepsAfter(
        gameId: String,
        afterActionIndex: Int,
    ): List<GameStepEntity> =
        getSteps(gameId).filter { step -> step.actionIndex > afterActionIndex }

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
        check(games.containsKey(game.id)) { "Game ${game.id} was not found." }
        games[game.id] = game
    }
}

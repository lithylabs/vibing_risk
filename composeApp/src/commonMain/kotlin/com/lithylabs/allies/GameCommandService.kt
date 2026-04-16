package com.lithylabs.allies

import com.lithylabs.allies.game.*

class GameCommandService(
    private val gameStore: GameStore,
    private val gameBroadcaster: GameBroadcaster,
    private val mapConfig: MapConfig,
) {
    fun submitAction(
        gameId: String,
        action: GameAction,
    ): GameActionResult {
        val game = gameStore.getGame(gameId)
        val hosted = GameHost.submitAction(
            game = game,
            mapConfig = mapConfig,
            action = action,
        )
        if (hosted.result is GameActionResult.Rejected) {
            return hosted.result
        }

        val newActions = hosted.game.actions.drop(game.actions.size)
        gameStore.storeGame(hosted.game)
        gameBroadcaster.broadcastGame(hosted.game, newActions)

        return hosted.result
    }
}

package com.lithylabs.allies.shared.game.host

import com.lithylabs.allies.shared.game.host.store.*
import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.map.*
import com.lithylabs.allies.shared.game.model.view.*


class GameCommandService(
    private val gameStore: GameStore,
    private val gameSubscriptionHub: GameSubscriptionHub,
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

        gameStore.storeGame(hosted.game)
        val subscribedPlayerIds = gameSubscriptionHub.subscribedPlayerIds()
        if (subscribedPlayerIds.isEmpty()) {
            return hosted.result
        }
        gameSubscriptionHub.broadcastGame(
            updates = hosted.game.toPlayerUpdates(
                playerIds = subscribedPlayerIds.toList(),
                fromActionIndex = game.actions.size,
            ),
        )

        return hosted.result
    }
}

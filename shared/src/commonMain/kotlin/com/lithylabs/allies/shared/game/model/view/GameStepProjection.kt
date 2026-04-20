package com.lithylabs.allies.shared.game.model.view

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.host.store.*

fun StoredGame.toSteps(viewerPlayerId: Int): List<GameStep> =
    toSteps(viewerPlayerId, fromActionIndex = 0)

fun StoredGame.toSteps(
    viewerPlayerId: Int,
    fromActionIndex: Int,
): List<GameStep> =
    actions.drop(fromActionIndex).mapIndexed { index, action ->
        val state = GameLogic.projectActions(
            initialGameState = initialGameState,
            actions = actions.take(fromActionIndex + index + 1),
        )
        GameStep(
            action = action,
            view = state.toView(viewerPlayerId),
        )
    }

fun StoredGame.toPlayerUpdates(
    playerIds: List<Int>,
    fromActionIndex: Int,
): List<PlayerGameUpdate> =
    playerIds.map { playerId ->
        PlayerGameUpdate(
            playerId = playerId,
            steps = toSteps(
                viewerPlayerId = playerId,
                fromActionIndex = fromActionIndex,
            ),
        )
    }.filter { update -> update.steps.isNotEmpty() }

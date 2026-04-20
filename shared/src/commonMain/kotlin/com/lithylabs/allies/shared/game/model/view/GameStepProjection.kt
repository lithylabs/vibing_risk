package com.lithylabs.allies.shared.game.model.view

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.game.host.*
import com.lithylabs.allies.shared.game.host.store.*

fun GameEntity.toSteps(viewerPlayerId: Int): List<GameViewStep> =
    toSteps(viewerPlayerId, fromActionIndex = 0)

fun GameEntity.toSteps(
    viewerPlayerId: Int,
    fromActionIndex: Int,
): List<GameViewStep> =
    steps.drop(fromActionIndex).map { step ->
        GameViewStep(
            action = step.action,
            view = step.gameState.toView(viewerPlayerId),
        )
    }

fun GameEntity.toPlayerUpdates(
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

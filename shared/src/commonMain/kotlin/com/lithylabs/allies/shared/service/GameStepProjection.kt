package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

fun GameEntity.toSteps(viewerPlayerId: Int): List<GameViewStep> =
    GameMgr.toViewSteps(steps, viewerPlayerId)

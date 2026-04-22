package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*

data class SubmitActionResult(
    val actionStep: GameStep,
    val aiSteps: List<GameStep>,
)

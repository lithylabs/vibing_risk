package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*

val JeffreyObjectiveRanking = ObjectiveRanking(
    mapOf(
        JeffreyTradeCardsObjective::class to 100,
        JeffreyContinentConsolidateObjective::class to 99,
        JeffreyKillPlayerObjective::class to 90,
        JeffreyEnemyObjective::class to 85,
        JeffreyContinentCaptureObjective::class to 80,
        JeffreyStrandedGetCardObjective::class to 75,
        JeffreyContinentCardObjective::class to 70,
        JeffreyGetCardObjective::class to 60,
        JeffreyContinentDraftObjective::class to 50,
        JeffreyFortifyObjective::class to 40,
        JeffreyRandomDraftObjective::class to 10,
        JeffreyRandomAttackObjective::class to 0,
    )
)

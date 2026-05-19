package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*

val JeffreyObjectiveRanking = ObjectiveRanking(
    mapOf(
        JeffreyTradeCardsObjective::class to 100,
        JeffreyGetCardObjective::class to 60,
        JeffreyContinentObjective::class to 40,
        JeffreyRandomDraftObjective::class to 0,
        JeffreyKillPlayerObjective::class to 0,
        JeffreyRandomAttackObjective::class to 0,
    )
)

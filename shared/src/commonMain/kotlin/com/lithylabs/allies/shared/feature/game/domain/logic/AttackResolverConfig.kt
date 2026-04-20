package com.lithylabs.allies.shared.feature.game.domain.logic

data class AttackResolverConfig(
    val guaranteedWinRatio: Double = 2.0,
    val guaranteedLossRatio: Double = 0.5,
    val winCurve: Double = 1.25,
    val dominantWinnerLossRate: Double = 0.5,
    val maxWinnerLossRate: Double = 0.95,
    val lossCurve: Double = 1.0,
    val lossSpread: Double = 0.18,
)

package com.lithylabs.allies.compose.screens.game

import kotlin.time.*
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

enum class PlaybackSpeed(
    val label: String,
    val aiActionDelay: Duration,
) {
    Slow(
        label = "Slow",
        aiActionDelay = 1.5.seconds,
    ),
    Normal(
        label = "Normal",
        aiActionDelay = 1.seconds,
    ),
    Fast(
        label = "Fast",
        aiActionDelay = 500.milliseconds,
    ),
    Zippy(
        label = "Zippy",
        aiActionDelay = 100.milliseconds,
    ),
}

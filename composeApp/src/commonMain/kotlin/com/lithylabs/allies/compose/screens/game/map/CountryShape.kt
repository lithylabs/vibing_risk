package com.lithylabs.allies.compose.screens.game.map

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

data class CountryShape(
    val country: MapCountryConfig,
    val path: Path,
    val hitTester: PathHitTester,
    val center: Offset,
)

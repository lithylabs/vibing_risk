package com.lithylabs.allies.compose.screens.game.map

import com.lithylabs.allies.shared.ui.*

data class MapUiState(
    val selectedCountry: String? = null,
    val targetCountry: String? = null,
    val troopSliderValue: Int = 1,
)

internal fun MapUiState.toUiState(): UiState =
    UiState(
        selectedCountry = selectedCountry,
        targetCountry = targetCountry,
        troopSliderValue = troopSliderValue,
    )

internal fun UiState.toMapUiState(): MapUiState =
    MapUiState(
        selectedCountry = selectedCountry,
        targetCountry = targetCountry,
        troopSliderValue = troopSliderValue,
    )

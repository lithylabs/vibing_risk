package com.lithylabs.allies.shared.ui

data class UiState(
    val selectedCountry: String? = null,
    val targetCountry: String? = null,
    val troopSliderValue: Int = 1,
)
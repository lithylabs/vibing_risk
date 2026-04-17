package com.lithylabs.allies.shared.game.model.view

data class UiState(
    val selectedCountry: String? = null,
    val targetCountry: String? = null,
    val troopSliderValue: Int = 1,
)

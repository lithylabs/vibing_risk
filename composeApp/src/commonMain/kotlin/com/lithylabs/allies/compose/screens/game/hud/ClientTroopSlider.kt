package com.lithylabs.allies.compose.screens.game.hud

data class ClientTroopSlider(
    val label: String,
    val min: Int,
    val max: Int,
    val value: Int,
    val defaultClickValue: Int? = null,
    val primaryActionLabel: String? = null,
    val secondaryActionLabel: String? = null,
)

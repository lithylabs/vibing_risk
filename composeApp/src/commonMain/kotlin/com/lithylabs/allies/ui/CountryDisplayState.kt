package com.lithylabs.allies.ui

import androidx.compose.ui.graphics.*

data class CountryDisplayState(
    val baseColor: Color,
    val highlightColor: Color,
    val darkColor: Color,
    val targetBorderColor: Color?,
    val isSelected: Boolean,
    val isTargeted: Boolean,
    val isHighlighted: Boolean,
    val draftedTroops: Int,
)

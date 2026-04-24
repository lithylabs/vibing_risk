package com.lithylabs.allies.compose.screens.game.map

data class PlayerColors(
    val baseArgb: Int,
    val highlightArgb: Int,
    val darkArgb: Int,
    val textArgb: Int,
) {
    constructor(
        baseHex: String,
        highlightHex: String,
        darkHex: String,
        textHex: String,
    ) : this(
        baseArgb = argbColor(baseHex),
        highlightArgb = argbColor(highlightHex),
        darkArgb = argbColor(darkHex),
        textArgb = argbColor(textHex),
    )
}

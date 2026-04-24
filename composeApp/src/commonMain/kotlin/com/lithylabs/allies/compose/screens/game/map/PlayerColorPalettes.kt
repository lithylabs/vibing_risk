package com.lithylabs.allies.compose.screens.game.map

import com.lithylabs.allies.shared.feature.game.domain.state.*

object PlayerColorPalettes {
    private val default = listOf(
        PlayerColors(
            baseHex = "#E53935",
            highlightHex = "#FF6F60",
            darkHex = "#AB000D",
            textHex = "#FFFFFF",
        ),
        PlayerColors(
            baseHex = "#1E88E5",
            highlightHex = "#6AB7FF",
            darkHex = "#005CB2",
            textHex = "#FFFFFF",
        ),
        PlayerColors(
            baseHex = "#43A047",
            highlightHex = "#76D275",
            darkHex = "#00701A",
            textHex = "#FFFFFF",
        ),
        PlayerColors(
            baseHex = "#FDD835",
            highlightHex = "#FFFF6B",
            darkHex = "#C6A700",
            textHex = "#1B1B1B",
        ),
        PlayerColors(
            baseHex = "#8E24AA",
            highlightHex = "#C158DC",
            darkHex = "#5C007A",
            textHex = "#FFFFFF",
        ),
        PlayerColors(
            baseHex = "#FB8C00",
            highlightHex = "#FFBD45",
            darkHex = "#C25E00",
            textHex = "#1B1B1B",
        ),
    )

    fun colorsFor(player: PlayerView): PlayerColors =
        default[player.colorPaletteIndex.mod(default.size)]
}

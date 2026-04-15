package com.lithylabs.allies.ui

fun argbColor(hex: String): Int {
    require(hex.length == 7 && hex.first() == '#') {
        "Expected color in #RRGGBB format."
    }
    return ("FF" + hex.drop(1)).toUInt(16).toInt()
}

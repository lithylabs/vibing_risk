package com.lithylabs.allies.shared.game.service

enum class GameServiceRequestType(
    val wireName: String,
) {
    SubmitAction("submitAction"),
    Subscribe("subscribe");

    companion object {
        fun fromWireName(wireName: String): GameServiceRequestType? =
            entries.firstOrNull { type -> type.wireName == wireName }
    }
}

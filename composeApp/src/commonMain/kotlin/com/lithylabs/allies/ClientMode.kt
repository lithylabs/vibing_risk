package com.lithylabs.allies

sealed interface ClientMode {
    data object Playing : ClientMode
    data class Watching(val playerId: String) : ClientMode
}

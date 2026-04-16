package com.lithylabs.allies

data class HandoffState(
    val playerId: Int,
    val fromActionIndex: Int,
    val toActionIndex: Int,
)

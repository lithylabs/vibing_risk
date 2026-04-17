package com.lithylabs.allies

import kotlinx.serialization.*

@Serializable
data class GameServiceResponse(
    val type: String,
    val status: String,
)

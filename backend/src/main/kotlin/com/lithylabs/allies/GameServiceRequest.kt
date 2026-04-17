package com.lithylabs.allies

import kotlinx.serialization.*

@Serializable
data class GameServiceRequest(
    val type: String,
)

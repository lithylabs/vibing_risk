package com.lithylabs.allies

import kotlinx.serialization.*

@Serializable
data class HelloWorldResponse(
    val message: String,
)

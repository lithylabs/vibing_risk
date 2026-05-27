package com.lithylabs.allies

import kotlinx.serialization.*

@Serializable
data class HelloWorldRequest(
    val name: String? = null,
)

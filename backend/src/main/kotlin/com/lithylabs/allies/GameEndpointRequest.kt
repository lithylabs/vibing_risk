package com.lithylabs.allies

data class GameEndpointRequest(
    val body: String?,
    val method: String,
    val path: String,
    val requestId: String,
)


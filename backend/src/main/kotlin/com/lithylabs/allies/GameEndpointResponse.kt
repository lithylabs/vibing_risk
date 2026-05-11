package com.lithylabs.allies

data class GameEndpointResponse(
    val statusCode: Int,
    val headers: Map<String, String>,
    val body: String,
)


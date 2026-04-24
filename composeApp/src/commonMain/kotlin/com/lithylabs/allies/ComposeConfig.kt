package com.lithylabs.allies

data class ComposeConfig(
    val gameApiBaseUrl: String,
)

expect fun defaultComposeConfig(): ComposeConfig

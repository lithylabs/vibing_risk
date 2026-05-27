package com.lithylabs.allies

data class ComposeConfig(
    val gameApiBaseUrl: String = "https://ix5mrhxpw4.execute-api.us-west-2.amazonaws.com/Prod/game",
)

data class ComposeConfigOverride(
    val gameApiBaseUrl: String? = null,
)

fun ComposeConfig.withOverride(override: ComposeConfigOverride): ComposeConfig = copy(
    gameApiBaseUrl = override.gameApiBaseUrl ?: gameApiBaseUrl,
)

fun defaultComposeConfig(): ComposeConfig = ComposeConfig().withOverride(
    composeConfigOverride(),
)

expect fun composeConfigOverride(): ComposeConfigOverride

package com.lithylabs.allies

object ServerConfig {
    val PlayerTable = envOrDefault("PLAYER_TABLE_NAME", "AlliesPlayerTable")
    val GameTable = envOrDefault("GAME_TABLE_NAME", "AlliesGameTable")
    val GameStepTable = envOrDefault("GAME_STEP_TABLE_NAME", "AlliesGameStepTable")
    val AwsRegion = envOrDefault("AWS_REGION", "us-west-2")
    val DynamoDbEndpoint: String? = envOrDefault("DYNAMODB_ENDPOINT")

    private fun envOrDefault(
        propertyName: String,
        defaultValue: String? = null,
    ): String? = System.getenv(propertyName) ?: defaultValue
}

package com.lithylabs.allies

object ServerConfig {
    val PlayerTable = envOrDefault("PLAYER_TABLE_NAME", "VrPlayerTable")
    val GameTable = envOrDefault("GAME_TABLE_NAME", "VrGameTable")
    val GameActionTable = envOrDefault("GAME_ACTION_TABLE_NAME", "VrGameActionTable")
    val GameSetupTable = envOrDefault("GAME_SETUP_TABLE_NAME", "VrGameSetupTable")
    val AiMemoryTable = envOrDefault("AI_MEMORY_TABLE_NAME", "VrAiMemoryTable")
    val AwsRegion = envOrDefault("AWS_REGION", "us-west-2")
    val DynamoDbEndpoint: String? = envOrDefault("DYNAMODB_ENDPOINT")

    private fun envOrDefault(
        propertyName: String,
        defaultValue: String? = null,
    ): String? = System.getenv(propertyName) ?: defaultValue
}

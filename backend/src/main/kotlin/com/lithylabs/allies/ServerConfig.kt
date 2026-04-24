package com.lithylabs.allies

object ServerConfig {
    val PlayerTable = envOrDefault("PLAYER_TABLE_NAME", "AlliesGameTable")
    val AwsRegion = envOrDefault("AWS_REGION", "us-west-2")
    val DynamoDbEndpoint: String? = envOrNull("DYNAMODB_ENDPOINT")

    private fun envOrDefault(
        propertyName: String,
        defaultValue: String,
    ): String = System.getenv(propertyName) ?: defaultValue

    @Suppress("SameParameterValue")
    private fun envOrNull(propertyName: String): String? = System.getenv(propertyName)
}

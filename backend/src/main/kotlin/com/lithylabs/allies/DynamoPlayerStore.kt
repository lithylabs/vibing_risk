package com.lithylabs.allies

import com.lithylabs.allies.shared.service.*
import software.amazon.awssdk.auth.credentials.*
import software.amazon.awssdk.regions.*
import software.amazon.awssdk.services.dynamodb.*
import software.amazon.awssdk.services.dynamodb.model.*
import java.net.*

class DynamoPlayerStore(
    private val tableName: String = ServerConfig.PlayerTable ?: error("PLAYER_TABLE_NAME must be configured"),
    private val dynamoDbClient: DynamoDbClient = createClient(),
) : PlayerStore {
    override fun getPlayer(playerId: String): PlayerEntity? =
        dynamoDbClient.getItem(
            GetItemRequest.builder()
                .tableName(tableName)
                .key(
                    mapOf(
                        "pk" to attributeValue("PLAYER#$playerId"),
                        "sk" to attributeValue("PLAYER"),
                    )
                )
                .consistentRead(true)
                .build()
        ).item().takeIf(Map<String, AttributeValue>::isNotEmpty)?.toPlayerEntity()

    override fun getPlayerByName(name: String): PlayerEntity? =
        dynamoDbClient.query(
            QueryRequest.builder()
                .tableName(tableName)
                .indexName(GSI1_NAME)
                .keyConditionExpression("gsi1pk = :gsi1pk AND gsi1sk = :gsi1sk")
                .expressionAttributeValues(
                    mapOf(
                        ":gsi1pk" to attributeValue("PLAYER_NAME#${normalizeName(name)}"),
                        ":gsi1sk" to attributeValue("PLAYER"),
                    )
                )
                .limit(1)
                .build()
        ).items().firstOrNull()?.toPlayerEntity()

    override fun storePlayer(player: PlayerEntity) {
        dynamoDbClient.putItem(
            PutItemRequest.builder()
                .tableName(tableName)
                .item(
                    mapOf(
                        "pk" to attributeValue("PLAYER#${player.id}"),
                        "sk" to attributeValue("PLAYER"),
                        "entityType" to attributeValue("PLAYER"),
                        "playerId" to attributeValue(player.id),
                        "name" to attributeValue(player.name),
                        "normalizedName" to attributeValue(normalizeName(player.name)),
                        "gsi1pk" to attributeValue("PLAYER_NAME#${normalizeName(player.name)}"),
                        "gsi1sk" to attributeValue("PLAYER"),
                    )
                )
                .build()
        )
    }

    private fun Map<String, AttributeValue>.toPlayerEntity(): PlayerEntity =
        PlayerEntity(
            id = getValue("playerId").s(),
            name = getValue("name").s(),
        )

    private fun normalizeName(name: String): String = name.trim().lowercase()

    companion object {
        private const val GSI1_NAME = "gsi1"

        private fun attributeValue(value: String): AttributeValue =
            AttributeValue.builder().s(value).build()

        private fun createClient(): DynamoDbClient {
            return DynamoDbClient.builder()
                .region(Region.of(ServerConfig.AwsRegion ?: error("AWS_REGION must be configured")))
                .apply {
                    val endpoint = ServerConfig.DynamoDbEndpoint
                    if (!endpoint.isNullOrBlank()) {
                        endpointOverride(URI.create(endpoint))
                        credentialsProvider(
                            StaticCredentialsProvider.create(
                                AwsBasicCredentials.create("local", "local"),
                            )
                        )
                    }
                }
                .build()
        }
    }
}

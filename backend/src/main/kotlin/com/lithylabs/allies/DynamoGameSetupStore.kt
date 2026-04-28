package com.lithylabs.allies

import com.lithylabs.allies.shared.service.*
import kotlinx.serialization.builtins.*
import kotlinx.serialization.json.*
import software.amazon.awssdk.auth.credentials.*
import software.amazon.awssdk.regions.*
import software.amazon.awssdk.services.dynamodb.*
import software.amazon.awssdk.services.dynamodb.model.*
import java.net.*

class DynamoGameSetupStore(
    private val tableName: String = ServerConfig.GameSetupTable ?: ErrorCode.GAME_SETUP_TABLE_MISSING.raise(),
    private val dynamoDbClient: DynamoDbClient = createClient(),
    private val json: Json = Json { classDiscriminator = "type" },
) : GameSetupStore {
    override fun getSetup(setupId: String): GameSetup =
        dynamoDbClient.getItem(
            GetItemRequest.builder()
                .tableName(tableName)
                .key(mapOf("setupId" to attributeValue(setupId)))
                .consistentRead(true)
                .build()
        ).item().takeIf(Map<String, AttributeValue>::isNotEmpty)?.toGameSetup()
            ?: ErrorCode.GAME_SETUP_NOT_FOUND.raise("setupId" to setupId)

    override fun storeSetup(setup: GameSetup) {
        dynamoDbClient.putItem(
            PutItemRequest.builder()
                .tableName(tableName)
                .item(
                    mapOf(
                        "setupId" to attributeValue(setup.id),
                        "status" to attributeValue(setup.status.name),
                        "createdAtEpochMillis" to numberAttributeValue(setup.createdAtEpochMillis),
                        "playersJson" to attributeValue(
                            json.encodeToString(
                                ListSerializer(GameSetupPlayer.serializer()),
                                setup.players,
                            )
                        ),
                        "startedGameId" to nullableAttributeValue(setup.startedGameId),
                        "gamePlayerAssignmentsJson" to attributeValue(
                            json.encodeToString(
                                MapSerializer(String.serializer(), Int.serializer()),
                                setup.gamePlayerAssignments,
                            )
                        ),
                    )
                )
                .build()
        )
    }

    override fun deleteSetup(setupId: String) {
        dynamoDbClient.deleteItem(
            DeleteItemRequest.builder()
                .tableName(tableName)
                .key(mapOf("setupId" to attributeValue(setupId)))
                .build()
        )
    }

    override fun listSetups(): List<GameSetup> =
        GameSetupStatus.entries
            .flatMap { status -> queryByStatus(status) }
            .sortedBy(GameSetup::createdAtEpochMillis)

    private fun queryByStatus(status: GameSetupStatus): List<GameSetup> =
        dynamoDbClient.query(
            QueryRequest.builder()
                .tableName(tableName)
                .indexName(STATUS_CREATED_AT_INDEX_NAME)
                .keyConditionExpression("#status = :status")
                .expressionAttributeNames(mapOf("#status" to "status"))
                .expressionAttributeValues(
                    mapOf(
                        ":status" to attributeValue(status.name),
                    )
                )
                .scanIndexForward(true)
                .build()
        ).items().map { item -> item.toGameSetup() }

    private fun Map<String, AttributeValue>.toGameSetup(): GameSetup =
        GameSetup(
            id = getValue("setupId").s(),
            status = GameSetupStatus.valueOf(getValue("status").s()),
            players = json.decodeFromString(
                ListSerializer(GameSetupPlayer.serializer()),
                getValue("playersJson").s(),
            ),
            createdAtEpochMillis = getValue("createdAtEpochMillis").n().toLong(),
            startedGameId = get("startedGameId")?.s(),
            gamePlayerAssignments = json.decodeFromString(
                MapSerializer(String.serializer(), Int.serializer()),
                getValue("gamePlayerAssignmentsJson").s(),
            ),
        )

    companion object {
        private const val STATUS_CREATED_AT_INDEX_NAME = "statusCreatedAtIndex"

        private fun attributeValue(value: String): AttributeValue =
            AttributeValue.builder().s(value).build()

        private fun nullableAttributeValue(value: String?): AttributeValue =
            if (value == null) {
                AttributeValue.builder().nul(true).build()
            } else {
                attributeValue(value)
            }

        private fun numberAttributeValue(value: Long): AttributeValue =
            AttributeValue.builder().n(value.toString()).build()

        private fun createClient(): DynamoDbClient =
            DynamoDbClient.builder()
                .region(Region.of(ServerConfig.AwsRegion ?: ErrorCode.AWS_REGION_MISSING.raise()))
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

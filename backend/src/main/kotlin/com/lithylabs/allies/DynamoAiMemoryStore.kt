package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.service.*
import kotlinx.serialization.json.*
import software.amazon.awssdk.auth.credentials.*
import software.amazon.awssdk.regions.*
import software.amazon.awssdk.services.dynamodb.*
import software.amazon.awssdk.services.dynamodb.model.*
import java.net.*
import java.util.*

class DynamoAiMemoryStore(
    private val tableName: String = ServerConfig.AiMemoryTable ?: ErrorCode.AI_MEMORY_TABLE_MISSING.raise(),
    private val dynamoDbClient: DynamoDbClient = createClient(),
    private val json: Json = Json { classDiscriminator = "type" },
    private val nextMemoryId: () -> String = { UUID.randomUUID().toString() },
) : AiMemoryStore {
    override fun getMemory(
        gameId: String,
        playerId: String,
    ): AiMemory? =
        queryMemoryEntity(
            gameId = gameId,
            playerId = playerId,
        )?.toMemory()

    override fun saveMemory(
        gameId: String,
        playerId: String,
        memory: AiMemory,
    ) {
        val existing = queryMemoryEntity(
            gameId = gameId,
            playerId = playerId,
        )
        val entity = memory.toEntity(
            memoryId = existing?.memoryId ?: nextMemoryId(),
            gameId = gameId,
            playerId = playerId,
        )
        dynamoDbClient.putItem(
            PutItemRequest.builder()
                .tableName(tableName)
                .item(entity.toItem())
                .build()
        )
    }

    private fun queryMemoryEntity(
        gameId: String,
        playerId: String,
    ): AiMemoryEntity? =
        dynamoDbClient.query(
            QueryRequest.builder()
                .tableName(tableName)
                .indexName(GAME_PLAYER_INDEX_NAME)
                .keyConditionExpression("gameId = :gameId AND playerId = :playerId")
                .expressionAttributeValues(
                    mapOf(
                        ":gameId" to attributeValue(gameId),
                        ":playerId" to attributeValue(playerId),
                    )
                )
                .limit(1)
                .consistentRead(false)
                .build()
        ).items().firstOrNull()?.toAiMemoryEntity()

    private fun AiMemory.toEntity(
        memoryId: String,
        gameId: String,
        playerId: String,
    ): AiMemoryEntity =
        when (this) {
            is JeffreyMemory -> AiMemoryEntity(
                memoryId = memoryId,
                gameId = gameId,
                playerId = playerId,
                memoryType = JEFFREY_MEMORY_TYPE,
                memoryJson = json.encodeToString(JeffreyMemory.serializer(), this),
            )
            else -> error("Unsupported AI memory type ${this::class.simpleName ?: this::class.toString()}")
        }

    private fun AiMemoryEntity.toMemory(): AiMemory =
        when (memoryType) {
            JEFFREY_MEMORY_TYPE -> json.decodeFromString(
                JeffreyMemory.serializer(),
                memoryJson,
            )
            else -> error("Unsupported AI memory type $memoryType")
        }

    private fun AiMemoryEntity.toItem(): Map<String, AttributeValue> =
        mapOf(
            "memoryId" to attributeValue(memoryId),
            "gameId" to attributeValue(gameId),
            "playerId" to attributeValue(playerId),
            "memoryType" to attributeValue(memoryType),
            "memoryJson" to attributeValue(memoryJson),
        )

    private fun Map<String, AttributeValue>.toAiMemoryEntity(): AiMemoryEntity =
        AiMemoryEntity(
            memoryId = getValue("memoryId").s(),
            gameId = getValue("gameId").s(),
            playerId = getValue("playerId").s(),
            memoryType = getValue("memoryType").s(),
            memoryJson = getValue("memoryJson").s(),
        )

    companion object {
        private const val GAME_PLAYER_INDEX_NAME = "gamePlayerIndex"
        private const val JEFFREY_MEMORY_TYPE = "JeffreyMemory"

        private fun attributeValue(value: String): AttributeValue =
            AttributeValue.builder().s(value).build()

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

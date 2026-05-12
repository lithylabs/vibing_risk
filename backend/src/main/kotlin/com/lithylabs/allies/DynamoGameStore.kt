package com.lithylabs.allies

import com.lithylabs.allies.shared.service.*
import kotlinx.serialization.json.*
import software.amazon.awssdk.auth.credentials.*
import software.amazon.awssdk.regions.*
import software.amazon.awssdk.services.dynamodb.*
import software.amazon.awssdk.services.dynamodb.model.*
import java.net.*

class DynamoGameStore(
    private val gameTableName: String = ServerConfig.GameTable ?: ErrorCode.GAME_TABLE_MISSING.raise(),
    private val gameStepTableName: String = ServerConfig.GameStepTable ?: ErrorCode.GAME_STEP_TABLE_MISSING.raise(),
    private val dynamoDbClient: DynamoDbClient = createClient(),
    private val json: Json = Json { classDiscriminator = "type" },
) : GameStore {
    override fun getGame(gameId: String): GameEntity =
        dynamoDbClient.getItem(
            GetItemRequest.builder()
                .tableName(gameTableName)
                .key(mapOf("gameId" to attributeValue(gameId)))
                .consistentRead(true)
                .build()
        ).item().takeIf(Map<String, AttributeValue>::isNotEmpty)?.toGameEntity()
            ?: ErrorCode.GAME_NOT_FOUND.raise("gameId" to gameId)

    override fun getSteps(gameId: String): List<GameStepEntity> =
        querySteps(gameId = gameId)

    override fun getStepsAfter(
        gameId: String,
        afterActionIndex: Int,
    ): List<GameStepEntity> =
        querySteps(
            gameId = gameId,
            afterActionIndex = afterActionIndex,
        )

    override fun getLatestStep(gameId: String): GameStepEntity? =
        dynamoDbClient.query(
            QueryRequest.builder()
                .tableName(gameStepTableName)
                .keyConditionExpression("gameId = :gameId")
                .expressionAttributeValues(
                    mapOf(
                        ":gameId" to attributeValue(gameId),
                    )
                )
                .scanIndexForward(false)
                .limit(1)
                .consistentRead(true)
                .build()
        ).items().firstOrNull()?.toGameStepEntity()

    override fun createGame(
        game: GameEntity,
        steps: List<GameStepEntity>,
    ) {
        putGame(game)
        appendSteps(game.id, steps)
    }

    override fun appendSteps(
        gameId: String,
        steps: List<GameStepEntity>,
    ) {
        steps.forEach { step ->
            if (step.gameId != gameId) {
                ErrorCode.STEP_GAME_MISMATCH.raise(
                    "stepGameId" to step.gameId,
                    "gameId" to gameId,
                )
            }
            dynamoDbClient.putItem(
                PutItemRequest.builder()
                    .tableName(gameStepTableName)
                    .item(
                        mapOf(
                            "gameId" to attributeValue(step.gameId),
                            "actionIndex" to numberAttributeValue(step.actionIndex),
                            "step" to attributeValue(
                                json.encodeToString(
                                    GameStepEntity.serializer(),
                                    step,
                                )
                            ),
                        )
                    )
                    .build()
            )
        }
    }

    override fun updateGame(game: GameEntity) {
        putGame(game)
    }

    private fun querySteps(
        gameId: String,
        afterActionIndex: Int? = null,
    ): List<GameStepEntity> {
        val items = mutableListOf<Map<String, AttributeValue>>()
        var exclusiveStartKey: Map<String, AttributeValue>? = null
        do {
            val expressionAttributeValues = mutableMapOf(
                ":gameId" to attributeValue(gameId),
            )
            val keyConditionExpression = if (afterActionIndex == null) {
                "gameId = :gameId"
            } else {
                expressionAttributeValues[":afterActionIndex"] = numberAttributeValue(afterActionIndex)
                "gameId = :gameId AND actionIndex > :afterActionIndex"
            }
            val response = dynamoDbClient.query(
                QueryRequest.builder()
                    .tableName(gameStepTableName)
                    .keyConditionExpression(keyConditionExpression)
                    .expressionAttributeValues(expressionAttributeValues)
                    .scanIndexForward(true)
                    .consistentRead(true)
                    .exclusiveStartKey(exclusiveStartKey)
                    .build()
            )
            items += response.items()
            exclusiveStartKey = response.lastEvaluatedKey().takeIf { it.isNotEmpty() }
        } while (exclusiveStartKey != null)
        return items.map { item -> item.toGameStepEntity() }
    }

    private fun putGame(game: GameEntity) {
        dynamoDbClient.putItem(
            PutItemRequest.builder()
                .tableName(gameTableName)
                .item(
                    mapOf(
                        "gameId" to attributeValue(game.id),
                        "lastActionIndex" to numberAttributeValue(game.lastActionIndex),
                    )
                )
                .build()
        )
    }

    private fun Map<String, AttributeValue>.toGameEntity(): GameEntity =
        GameEntity(
            id = getValue("gameId").s(),
            lastActionIndex = this["lastActionIndex"]?.n()?.toInt()
                ?: (getValue("nextActionIndex").n().toInt() - 1),
        )

    private fun Map<String, AttributeValue>.toGameStepEntity(): GameStepEntity =
        json.decodeFromString(GameStepEntity.serializer(), getValue("step").s())

    companion object {
        private fun attributeValue(value: String): AttributeValue =
            AttributeValue.builder().s(value).build()

        private fun numberAttributeValue(value: Int): AttributeValue =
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

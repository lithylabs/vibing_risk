package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.service.*
import kotlinx.serialization.json.*
import software.amazon.awssdk.auth.credentials.*
import software.amazon.awssdk.regions.*
import software.amazon.awssdk.services.dynamodb.*
import software.amazon.awssdk.services.dynamodb.model.*
import java.net.*

class DynamoGameStore(
    private val gameTableName: String = ServerConfig.GameTable ?: ErrorCode.GAME_TABLE_MISSING.raise(),
    private val gameActionTableName: String = ServerConfig.GameActionTable ?: ErrorCode.GAME_ACTION_TABLE_MISSING.raise(),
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

    override fun getActions(gameId: String): List<GameActionEntity> =
        queryActions(gameId = gameId)

    override fun getActionsAfter(
        gameId: String,
        afterActionIndex: Int,
    ): List<GameActionEntity> =
        queryActions(
            gameId = gameId,
            afterActionIndex = afterActionIndex,
        )

    override fun getLatestAction(gameId: String): GameActionEntity? =
        dynamoDbClient.query(
            QueryRequest.builder()
                .tableName(gameActionTableName)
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
        ).items().firstOrNull()?.toGameActionEntity()

    override fun createGame(
        game: GameEntity,
        actions: List<GameActionEntity>,
    ) {
        putGame(game)
        appendActions(game.id, actions)
    }

    override fun appendActions(
        gameId: String,
        actions: List<GameActionEntity>,
    ) {
        actions.forEach { action ->
            if (action.gameId != gameId) {
                ErrorCode.ACTION_GAME_MISMATCH.raise(
                    "actionGameId" to action.gameId,
                    "gameId" to gameId,
                )
            }
            dynamoDbClient.putItem(
                PutItemRequest.builder()
                    .tableName(gameActionTableName)
                    .item(
                        mapOf(
                            "gameId" to attributeValue(action.gameId),
                            "actionIndex" to numberAttributeValue(action.actionIndex),
                            "action" to attributeValue(
                                json.encodeToString(
                                    GameActionEntity.serializer(),
                                    action,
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

    private fun queryActions(
        gameId: String,
        afterActionIndex: Int? = null,
    ): List<GameActionEntity> {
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
                    .tableName(gameActionTableName)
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
        return items.map { item -> item.toGameActionEntity() }
    }

    private fun putGame(game: GameEntity) {
        dynamoDbClient.putItem(
            PutItemRequest.builder()
                .tableName(gameTableName)
                .item(
                    mapOf(
                        "gameId" to attributeValue(game.id),
                        "lastActionIndex" to numberAttributeValue(game.lastActionIndex),
                        "initialGameState" to attributeValue(
                            json.encodeToString(
                                GameState.serializer(),
                                game.initialGameState,
                            )
                        ),
                        "currentGameState" to attributeValue(
                            json.encodeToString(
                                GameState.serializer(),
                                game.currentGameState,
                            )
                        ),
                    )
                )
                .build()
        )
    }

    private fun Map<String, AttributeValue>.toGameEntity(): GameEntity =
        GameEntity(
            id = getValue("gameId").s(),
            lastActionIndex = getValue("lastActionIndex").n().toInt(),
            initialGameState = json.decodeFromString(
                GameState.serializer(),
                getValue("initialGameState").s(),
            ),
            currentGameState = json.decodeFromString(
                GameState.serializer(),
                getValue("currentGameState").s(),
            ),
        )

    private fun Map<String, AttributeValue>.toGameActionEntity(): GameActionEntity =
        json.decodeFromString(GameActionEntity.serializer(), getValue("action").s())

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

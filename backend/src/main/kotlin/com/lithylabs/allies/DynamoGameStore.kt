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
        dynamoDbClient.query(
            QueryRequest.builder()
                .tableName(gameStepTableName)
                .keyConditionExpression("gameId = :gameId")
                .expressionAttributeValues(
                    mapOf(
                        ":gameId" to attributeValue(gameId),
                    )
                )
                .scanIndexForward(true)
                .build()
        ).items().map { item -> item.toGameStepEntity() }

    override fun getStepsAfter(
        gameId: String,
        afterActionIndex: Int,
    ): List<GameStepEntity> =
        dynamoDbClient.query(
            QueryRequest.builder()
                .tableName(gameStepTableName)
                .keyConditionExpression("gameId = :gameId AND actionIndex > :afterActionIndex")
                .expressionAttributeValues(
                    mapOf(
                        ":gameId" to attributeValue(gameId),
                        ":afterActionIndex" to numberAttributeValue(afterActionIndex),
                    )
                )
                .scanIndexForward(true)
                .build()
        ).items().map { item -> item.toGameStepEntity() }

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

    private fun putGame(game: GameEntity) {
        dynamoDbClient.putItem(
            PutItemRequest.builder()
                .tableName(gameTableName)
                .item(
                    mapOf(
                        "gameId" to attributeValue(game.id),
                        "initialGameState" to attributeValue(
                            json.encodeToString(GameState.serializer(), game.initialGameState),
                        ),
                        "currentGameState" to attributeValue(
                            json.encodeToString(GameState.serializer(), game.currentGameState),
                        ),
                        "nextActionIndex" to numberAttributeValue(game.nextActionIndex),
                    )
                )
                .build()
        )
    }

    private fun Map<String, AttributeValue>.toGameEntity(): GameEntity =
        GameEntity(
            id = getValue("gameId").s(),
            initialGameState = json.decodeFromString(
                GameState.serializer(),
                getValue("initialGameState").s(),
            ),
            currentGameState = json.decodeFromString(
                GameState.serializer(),
                getValue("currentGameState").s(),
            ),
            nextActionIndex = getValue("nextActionIndex").n().toInt(),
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

package com.lithylabs.allies

import com.lithylabs.allies.shared.service.*
import kotlinx.serialization.*
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.json.*

class GameServiceKtorHandler(
    private val gameService: GameService = GameService(
        playerStore = DynamoPlayerStore(),
        gameStore = DynamoGameStore(),
        gameSetupStore = DynamoGameSetupStore(),
    ),
) {
    @Serializable
    data class ErrorResponse(
        val error: String,
        val type: String,
        val message: String,
        val requestId: String,
        val params: Map<String, String> = emptyMap(),
        val expectedTypeField: String? = null,
        val example: JsonObject? = null,
    )

    val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }

    fun decodeRequest(body: String?): GameServiceRequest {
        val normalizedBody = body?.takeIf { it.isNotBlank() }
            ?: ErrorCode.REQUEST_TYPE_MISSING.raise()
        val element = runCatching {
            json.parseToJsonElement(normalizedBody)
        }.getOrElse {
            ErrorCode.INVALID_JSON.raise()
        }
        val requestObject = element as? JsonObject
            ?: ErrorCode.REQUEST_BODY_NOT_OBJECT.raise()
        if (requiresTypeDiscriminator(GameServiceRequest.serializer()) && "type" !in requestObject) {
            ErrorCode.REQUEST_TYPE_MISSING.raise()
        }
        return runCatching {
            json.decodeFromJsonElement(GameServiceRequest.serializer(), requestObject)
        }.getOrElse {
            ErrorCode.REQUEST_BODY_TYPE_MISMATCH.raise()
        }
    }

    fun handle(request: GameServiceRequest): GameServiceResponse =
        gameService.handle(request)

    fun encodeResponse(response: GameServiceResponse): String =
        json.encodeToString(GameServiceResponse.serializer(), response)

    fun errorResponse(
        error: Throwable,
        requestId: String,
    ): ErrorResponse =
        when {
            error is ErrorCodeException -> errorResponse(
                errorCode = error.errorCode,
                requestId = requestId,
                params = error.params,
                expectedTypeField = expectedTypeField(error),
                example = example(error),
            )
            isDynamoDbInvalidSecurityToken(error) -> errorResponse(
                errorCode = ErrorCode.DYNAMODB_CREDENTIALS_INVALID,
                requestId = requestId,
            )
            else -> errorResponse(
                errorCode = ErrorCode.INTERNAL_SERVER_ERROR,
                requestId = requestId,
            )
        }

    fun encodeError(error: ErrorResponse): String =
        json.encodeToString(ErrorResponse.serializer(), error)

    @OptIn(ExperimentalSerializationApi::class)
    private fun requiresTypeDiscriminator(serializer: KSerializer<*>): Boolean {
        var descriptor = serializer.descriptor
        while (descriptor.kind == StructureKind.CLASS && descriptor.isNullable) {
            if (descriptor.elementsCount == 0) {
                break
            }
            descriptor = descriptor.getElementDescriptor(0)
        }
        return descriptor.kind is PolymorphicKind
    }

    private fun errorResponse(
        errorCode: ErrorCode,
        requestId: String,
        params: Map<String, String> = emptyMap(),
        expectedTypeField: String? = null,
        example: JsonObject? = null,
    ): ErrorResponse =
        ErrorResponse(
            error = errorCode.code,
            type = errorCode.type.name,
            message = errorCode.renderMessage(params),
            requestId = requestId,
            params = params,
            expectedTypeField = expectedTypeField,
            example = example,
        )

    private fun expectedTypeField(error: ErrorCodeException): String? =
        if (isMissingTypeError(error)) "type" else null

    private fun example(error: ErrorCodeException): JsonObject? =
        if (isMissingTypeError(error)) loginExample() else null

    private fun isMissingTypeError(error: ErrorCodeException): Boolean =
        error.errorCode == ErrorCode.REQUEST_TYPE_MISSING

    private fun isDynamoDbInvalidSecurityToken(error: Throwable): Boolean =
        error.javaClass.name == "software.amazon.awssdk.services.dynamodb.model.DynamoDbException" &&
            error.message?.contains("security token", ignoreCase = true) == true

    private fun loginExample(): JsonObject = buildJsonObject {
        put("type", "login")
        put("username", "jeffrey")
    }
}

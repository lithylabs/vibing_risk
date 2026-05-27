package com.lithylabs.allies

import com.lithylabs.allies.shared.service.*
import kotlinx.serialization.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.json.*
import java.io.*

/**
 * Shared HTTP-style endpoint pipeline for [GameService].
 *
 * Ktor and Lambda adapters both convert their runtime request objects into [GameEndpointRequest]
 * and delegate here. This class owns transport behavior for the game API: decoding JSON into
 * [GameServiceRequest], calling [GameService.handle], encoding responses, mapping exceptions to
 * structured error responses and status codes, applying common headers, and logging one completed
 * request event. It should not contain game rules or typed game operation dispatch; those remain in
 * [GameService].
 */
class GameServiceEndpoint(
    private val gameService: GameService = GameService(
        playerStore = DynamoPlayerStore(),
        gameStore = DynamoGameStore(),
        gameSetupStore = DynamoGameSetupStore(),
        aiMemoryStore = DynamoAiMemoryStore(),
    ),
    private val logger: GameRequestLogger,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) {
    @Serializable
    private data class ErrorResponse(
        val error: String,
        val type: String,
        val message: String,
        val requestId: String,
        val params: Map<String, String> = emptyMap(),
        val expectedTypeField: String? = null,
        val example: JsonObject? = null,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }

    fun handle(request: GameEndpointRequest): GameEndpointResponse {
        val startedAt = nowMillis()
        var requestType: String? = null
        var caughtError: Throwable? = null
        val response = try {
            if (request.method.equals("OPTIONS", ignoreCase = true)) {
                optionsResponse()
            } else {
                val gameRequest = decodeRequest(request.body)
                requestType = gameRequest::class.simpleName
                successResponse(gameService.handle(gameRequest))
            }
        } catch (error: Throwable) {
            caughtError = error
            errorResponse(error, request.requestId)
        }
        logRequestComplete(
            request = request,
            response = response,
            requestType = requestType,
            durationMs = nowMillis() - startedAt,
            error = caughtError,
        )
        return response
    }

    private fun decodeRequest(body: String?): GameServiceRequest {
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

    private fun optionsResponse(): GameEndpointResponse =
        GameEndpointResponse(
            statusCode = 200,
            headers = responseHeaders,
            body = "",
        )

    private fun successResponse(response: GameServiceResponse): GameEndpointResponse =
        GameEndpointResponse(
            statusCode = 200,
            headers = responseHeaders,
            body = json.encodeToString(GameServiceResponse.serializer(), response),
        )

    private fun errorResponse(
        error: Throwable,
        requestId: String,
    ): GameEndpointResponse {
        val errorResponse = when {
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
        return GameEndpointResponse(
            statusCode = errorResponse.statusCode,
            headers = responseHeaders,
            body = json.encodeToString(ErrorResponse.serializer(), errorResponse.body),
        )
    }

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

    private data class ErrorEndpointResponse(
        val statusCode: Int,
        val body: ErrorResponse,
    )

    private fun errorResponse(
        errorCode: ErrorCode,
        requestId: String,
        params: Map<String, String> = emptyMap(),
        expectedTypeField: String? = null,
        example: JsonObject? = null,
    ): ErrorEndpointResponse =
        ErrorEndpointResponse(
            statusCode = errorCode.type.httpStatus,
            body = ErrorResponse(
                error = errorCode.code,
                type = errorCode.type.name,
                message = errorCode.renderMessage(params),
                requestId = requestId,
                params = params,
                expectedTypeField = expectedTypeField,
                example = example,
            ),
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

    private fun logRequestComplete(
        request: GameEndpointRequest,
        response: GameEndpointResponse,
        requestType: String?,
        durationMs: Long,
        error: Throwable?,
    ) {
        val responseError = response.bodyErrorOrNull()
        val message = buildString {
            append("request complete")
            append(" requestId=").append(request.requestId)
            append(" method=").append(request.method)
            append(" path=").append(request.path)
            append(" status=").append(response.statusCode)
            append(" durationMs=").append(durationMs)
            if (requestType != null) {
                append(" requestType=").append(requestType)
            }
            if (responseError != null) {
                append(" error=").append(responseError.error)
                append(" type=").append(responseError.type)
                append(" message=").append(responseError.message)
                if (responseError.params.isNotEmpty()) {
                    append(" params=").append(responseError.params)
                }
            }
        }
        when {
            response.statusCode >= 500 -> logger.error(message, error)
            response.statusCode >= 400 -> logger.warn(message)
            else -> logger.info(message)
        }
    }

    private fun GameEndpointResponse.bodyErrorOrNull(): ErrorResponse? =
        if (statusCode >= 400) {
            runCatching {
                json.decodeFromString(ErrorResponse.serializer(), body)
            }.getOrNull()
        } else {
            null
        }

    companion object {
        val responseHeaders: Map<String, String> = mapOf(
            "Content-Type" to "application/json",
            "Access-Control-Allow-Origin" to "*",
            "Access-Control-Allow-Headers" to "Content-Type",
            "Access-Control-Allow-Methods" to "OPTIONS,POST",
        )
    }
}

internal fun Throwable.stackTraceText(): String {
    val output = StringWriter()
    printStackTrace(PrintWriter(output))
    return output.toString()
}

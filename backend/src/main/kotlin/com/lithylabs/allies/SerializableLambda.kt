package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import com.lithylabs.allies.shared.service.*
import kotlinx.serialization.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.json.*
import java.io.*

abstract class SerializableLambda<Request, Response>(
    private val requestSerializer: KSerializer<Request>,
    private val responseSerializer: KSerializer<Response>,
) : RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {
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

    private val responseHeaders = mapOf(
        "Content-Type" to "application/json",
        "Access-Control-Allow-Origin" to "*",
        "Access-Control-Allow-Headers" to "Content-Type",
        "Access-Control-Allow-Methods" to "OPTIONS,POST",
    )

    protected val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }

    final override fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        context: Context,
    ): APIGatewayProxyResponseEvent =
        try {
            if (input.httpMethod.equals("OPTIONS", ignoreCase = true)) {
                optionsResponse()
            } else {
                val request = decodeRequest(input.body)
                logRequest(input, context, request)
                successResponse(handleRequest(input, request, context))
            }
        } catch (error: Throwable) {
            handleError(input, context, error)
        }

    protected abstract fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        request: Request,
        context: Context,
    ): Response

    protected open fun decodeRequest(body: String?): Request {
        val normalizedBody = body?.takeIf { it.isNotBlank() }
        if (normalizedBody == null) {
            return runCatching {
                json.decodeFromString(requestSerializer, "null")
            }.getOrElse {
                ErrorCode.REQUEST_TYPE_MISSING.raise()
            }
        }

        val element = runCatching {
            json.parseToJsonElement(normalizedBody)
        }.getOrElse {
            ErrorCode.INVALID_JSON.raise()
        }

        val requestObject = element as? JsonObject
            ?: ErrorCode.REQUEST_BODY_NOT_OBJECT.raise()

        if (requiresTypeDiscriminator() && "type" !in requestObject) {
            ErrorCode.REQUEST_TYPE_MISSING.raise()
        }

        return runCatching {
            json.decodeFromJsonElement(requestSerializer, requestObject)
        }.getOrElse {
            ErrorCode.REQUEST_BODY_TYPE_MISMATCH.raise()
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun requiresTypeDiscriminator(): Boolean {
        var descriptor = requestSerializer.descriptor
        while (descriptor.kind == StructureKind.CLASS && descriptor.isNullable) {
            if (descriptor.elementsCount == 0) {
                break
            }
            descriptor = descriptor.getElementDescriptor(0)
        }
        return descriptor.kind is PolymorphicKind
    }

    private fun loginExample(): JsonObject = buildJsonObject {
        put("type", "login")
        put("username", "jeffrey")
    }

    private fun optionsResponse(): APIGatewayProxyResponseEvent =
        APIGatewayProxyResponseEvent()
            .withStatusCode(200)
            .withHeaders(responseHeaders)
            .withBody("")

    private fun successResponse(response: Response): APIGatewayProxyResponseEvent =
        APIGatewayProxyResponseEvent()
            .withStatusCode(200)
            .withHeaders(responseHeaders)
            .withBody(json.encodeToString(responseSerializer, response))

    private fun handleError(
        input: APIGatewayProxyRequestEvent,
        context: Context,
        error: Throwable,
    ): APIGatewayProxyResponseEvent =
        when (error) {
            is ErrorCodeException -> {
                logApplicationError(input, context, error)
                errorResponse(
                    error = error,
                    requestId = context.awsRequestId,
                    expectedTypeField = expectedTypeField(error),
                    example = example(error),
                )
                    .toProxyResponse(error.errorCode.type.httpStatus)
            }
            else -> {
                logUnhandledError(input, context, error)
                errorResponse(ErrorCode.INTERNAL_SERVER_ERROR, context.awsRequestId)
                    .toProxyResponse(ErrorCode.INTERNAL_SERVER_ERROR.type.httpStatus)
            }
        }

    private fun ErrorResponse.toProxyResponse(statusCode: Int): APIGatewayProxyResponseEvent =
        APIGatewayProxyResponseEvent()
            .withStatusCode(statusCode)
            .withHeaders(responseHeaders)
            .withBody(json.encodeToString(this))

    private fun logRequest(
        input: APIGatewayProxyRequestEvent,
        context: Context,
        request: Request,
    ) {
        context.logger.log(
            "Handling request requestId=${context.awsRequestId} " +
                "function=${context.functionName} method=${input.httpMethod.orEmpty()} " +
                "path=${input.path.orEmpty()} requestType=${request?.let { it::class.simpleName } ?: "null"}"
        )
    }

    private fun logApplicationError(
        input: APIGatewayProxyRequestEvent,
        context: Context,
        error: ErrorCodeException,
    ) {
        context.logger.log(
            "Application request error requestId=${context.awsRequestId} " +
                "function=${context.functionName} method=${input.httpMethod.orEmpty()} " +
                "path=${input.path.orEmpty()} error=${error.errorCode.code} " +
                "type=${error.errorCode.type.name} message=${error.message} params=${error.params}"
        )
    }

    private fun logUnhandledError(
        input: APIGatewayProxyRequestEvent,
        context: Context,
        error: Throwable,
    ) {
        context.logger.log(
            "Unhandled request error requestId=${context.awsRequestId} " +
                "function=${context.functionName} method=${input.httpMethod.orEmpty()} " +
                "path=${input.path.orEmpty()} errorClass=${error::class.qualifiedName} " +
                "message=${error.message}\n${error.stackTraceText()}"
        )
    }

    private fun errorResponse(
        error: ErrorCodeException,
        requestId: String,
        expectedTypeField: String? = null,
        example: JsonObject? = null,
    ): ErrorResponse =
        errorResponse(
            errorCode = error.errorCode,
            requestId = requestId,
            params = error.params,
            expectedTypeField = expectedTypeField,
            example = example,
        )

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

    private fun Throwable.stackTraceText(): String {
        val output = StringWriter()
        printStackTrace(PrintWriter(output))
        return output.toString()
    }
}

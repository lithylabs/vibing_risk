package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import kotlinx.serialization.*
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.json.*

abstract class SerializableLambda<Request, Response>(
    private val requestSerializer: KSerializer<Request>,
    private val responseSerializer: KSerializer<Response>,
) : RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {
    @Serializable
    private data class ErrorResponse(
        val error: String,
        val message: String,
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
    ): APIGatewayProxyResponseEvent {
        if (input.httpMethod.equals("OPTIONS", ignoreCase = true)) {
            return APIGatewayProxyResponseEvent()
                .withStatusCode(200)
                .withHeaders(responseHeaders)
                .withBody("")
        }
        val request = try {
            decodeRequest(input.body)
        } catch (error: InvalidRequestException) {
            return APIGatewayProxyResponseEvent()
                .withStatusCode(400)
                .withHeaders(responseHeaders)
                .withBody(json.encodeToString(error.response))
        }
        val response = try {
            handleRequest(input, request, context)
        } catch (error: Throwable) {
            context.logger.log("Unhandled request error: ${error.message}")
            return APIGatewayProxyResponseEvent()
                .withStatusCode(500)
                .withHeaders(responseHeaders)
                .withBody(
                    json.encodeToString(
                        ErrorResponse(
                            error = "internal_server_error",
                            message = error.message ?: "Request failed.",
                        )
                    )
                )
        }
        return APIGatewayProxyResponseEvent()
            .withStatusCode(200)
            .withHeaders(responseHeaders)
            .withBody(json.encodeToString(responseSerializer, response))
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
                throw InvalidRequestException(
                    ErrorResponse(
                        error = "invalid_request",
                        message = "Request body must include type.",
                        expectedTypeField = "type",
                        example = loginExample(),
                    )
                )
            }
        }

        val element = runCatching {
            json.parseToJsonElement(normalizedBody)
        }.getOrElse {
            throw InvalidRequestException(
                ErrorResponse(
                    error = "invalid_json",
                    message = "Request body must be valid JSON.",
                )
            )
        }

        val requestObject = element as? JsonObject
            ?: throw InvalidRequestException(
                ErrorResponse(
                    error = "invalid_request",
                    message = "Request body must be a JSON object.",
                )
            )

        if (requiresTypeDiscriminator() && "type" !in requestObject) {
            throw InvalidRequestException(
                ErrorResponse(
                    error = "invalid_request",
                    message = "Request body must include type.",
                    expectedTypeField = "type",
                    example = loginExample(),
                )
            )
        }

        return runCatching {
            json.decodeFromJsonElement(requestSerializer, requestObject)
        }.getOrElse {
            throw InvalidRequestException(
                ErrorResponse(
                    error = "invalid_request",
                    message = "Request body must match the declared type.",
                )
            )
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

    private class InvalidRequestException(
        val response: ErrorResponse,
    ) : IllegalArgumentException(response.message)
}

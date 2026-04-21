package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import kotlinx.serialization.*
import kotlinx.serialization.json.*

abstract class SerializableLambda<Request, Response>(
    private val requestSerializer: KSerializer<Request>,
    private val responseSerializer: KSerializer<Response>,
) : RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {
    protected val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }

    final override fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        context: Context,
    ): APIGatewayProxyResponseEvent {
        val request = decodeRequest(input.body)
        val response = handleRequest(input, request, context)
        return APIGatewayProxyResponseEvent()
            .withStatusCode(200)
            .withHeaders(mapOf("Content-Type" to "application/json"))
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
            return json.decodeFromString(requestSerializer, "null")
        }

        return runCatching {
            json.decodeFromString(requestSerializer, normalizedBody)
        }.getOrElse { throw IllegalArgumentException("Request body must be valid JSON.") }
    }
}

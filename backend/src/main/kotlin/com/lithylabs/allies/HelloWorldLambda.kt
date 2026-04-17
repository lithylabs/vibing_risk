package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import kotlinx.serialization.json.*

class HelloWorldLambda : RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {
    override fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        context: Context,
    ): APIGatewayProxyResponseEvent {
        val body = input.body
            ?.takeIf { it.isNotBlank() }
            ?.let(::parseRequestBody)
            ?: emptyMap()
        val name = input.queryStringParameters
            ?.get("name")
            ?.takeIf { it.isNotBlank() }
            ?: body["name"]?.takeIf { it.isNotBlank() }
            ?: "world"
        context.logger.log("Handling hello request for $name")

        return APIGatewayProxyResponseEvent()
            .withStatusCode(200)
            .withHeaders(mapOf("Content-Type" to "application/json"))
            .withBody(
                buildJsonObject {
                    put("message", "Hello, $name!")
                }.toString()
            )
    }

    private fun parseRequestBody(body: String): Map<String, String> =
        runCatching {
            Json.parseToJsonElement(body)
                .jsonObject
                .mapNotNull { (key, value) ->
                    value.jsonPrimitive.contentOrNull?.let { key to it }
                }
                .toMap()
        }.getOrElse { throw IllegalArgumentException("Request body must be valid JSON.") }
}

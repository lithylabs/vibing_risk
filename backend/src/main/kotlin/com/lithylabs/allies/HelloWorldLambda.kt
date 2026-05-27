package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import kotlinx.serialization.builtins.*

class HelloWorldLambda : SerializableLambda<HelloWorldRequest?, HelloWorldResponse>(
    requestSerializer = HelloWorldRequest.serializer().nullable,
    responseSerializer = HelloWorldResponse.serializer(),
) {
    override fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        request: HelloWorldRequest?,
        context: Context,
    ): HelloWorldResponse {
        val name = input.queryStringParameters
            ?.get("name")
            ?.takeIf { it.isNotBlank() }
            ?: request?.name?.takeIf { it.isNotBlank() }
            ?: "world"
        context.logger.log("Handling hello request for $name")

        return HelloWorldResponse(message = "Hello, $name!")
    }
}

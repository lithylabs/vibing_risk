package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import kotlin.test.*

class HelloWorldLambdaTest {
    private val handler = HelloWorldLambda()

    @Test
    fun returnsGreetingForProvidedNameInBody() {
        val result = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody("""{"name":"Jeffrey"}"""),
            context = TestContext(),
        )

        assertEquals(200, result.statusCode)
        assertEquals("""{"message":"Hello, Jeffrey!"}""", result.body)
    }

    @Test
    fun defaultsToWorldWhenNameMissing() {
        val result = handler.handleRequest(
            input = APIGatewayProxyRequestEvent(),
            context = TestContext(),
        )

        assertEquals(200, result.statusCode)
        assertEquals("""{"message":"Hello, world!"}""", result.body)
    }

    @Test
    fun queryParameterOverridesBody() {
        val result = handler.handleRequest(
            input = APIGatewayProxyRequestEvent()
                .withBody("""{"name":"Ignored"}""")
                .withQueryStringParameters(mapOf("name" to "QueryName")),
            context = TestContext(),
        )

        assertEquals("""{"message":"Hello, QueryName!"}""", result.body)
    }

    @Test
    fun optionsRequestReturnsCorsHeaders() {
        val result = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withHttpMethod("OPTIONS"),
            context = TestContext(),
        )

        assertEquals(200, result.statusCode)
        assertEquals("*", result.headers?.get("Access-Control-Allow-Origin"))
        assertEquals("OPTIONS,POST", result.headers?.get("Access-Control-Allow-Methods"))
    }

    @Test
    fun unhandledErrorReturnsCorsHeaders() {
        val result = ThrowingLambda().handleRequest(
            input = APIGatewayProxyRequestEvent().withBody("""{"name":"Ignored"}"""),
            context = TestContext(),
        )

        assertEquals(500, result.statusCode)
        assertEquals("*", result.headers?.get("Access-Control-Allow-Origin"))
    }
}

private class ThrowingLambda : SerializableLambda<HelloWorldRequest, HelloWorldResponse>(
    requestSerializer = HelloWorldRequest.serializer(),
    responseSerializer = HelloWorldResponse.serializer(),
) {
    override fun handleRequest(
        input: APIGatewayProxyRequestEvent,
        request: HelloWorldRequest,
        context: Context,
    ): HelloWorldResponse {
        error("boom")
    }
}

private class TestContext : Context {
    override fun getAwsRequestId(): String = "test-request-id"

    override fun getLogGroupName(): String = "test-log-group"

    override fun getLogStreamName(): String = "test-log-stream"

    override fun getFunctionName(): String = "hello-world"

    override fun getFunctionVersion(): String = "1"

    override fun getInvokedFunctionArn(): String = "arn:aws:lambda:test"

    override fun getIdentity(): CognitoIdentity? = null

    override fun getClientContext(): ClientContext? = null

    override fun getRemainingTimeInMillis(): Int = 30_000

    override fun getMemoryLimitInMB(): Int = 512

    override fun getLogger(): LambdaLogger =
        object : LambdaLogger {
            override fun log(message: String) = Unit

            override fun log(message: ByteArray) = Unit
        }
}

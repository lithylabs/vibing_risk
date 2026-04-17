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

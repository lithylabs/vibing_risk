package com.lithylabs.allies

import com.amazonaws.services.lambda.runtime.*
import com.amazonaws.services.lambda.runtime.events.*
import kotlin.test.*

class GameServiceLambdaTest {
    private val handler = GameServiceLambda()

    @Test
    fun stubsSubmitActionRequests() {
        val result = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody("""{"type":"submitAction"}"""),
            context = GameServiceTestContext(),
        )

        assertEquals(200, result.statusCode)
        assertEquals("""{"type":"submitAction","status":"stubbed"}""", result.body)
    }

    @Test
    fun stubsSubscribeRequests() {
        val result = handler.handleRequest(
            input = APIGatewayProxyRequestEvent().withBody("""{"type":"subscribe"}"""),
            context = GameServiceTestContext(),
        )

        assertEquals(200, result.statusCode)
        assertEquals("""{"type":"subscribe","status":"stubbed"}""", result.body)
    }
}

private class GameServiceTestContext : Context {
    override fun getAwsRequestId(): String = "test-request-id"

    override fun getLogGroupName(): String = "test-log-group"

    override fun getLogStreamName(): String = "test-log-stream"

    override fun getFunctionName(): String = "game-service"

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

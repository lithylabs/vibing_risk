package com.lithylabs.allies

import com.lithylabs.allies.shared.*
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.*
import org.slf4j.*
import kotlin.random.*
import kotlin.time.Duration.Companion.milliseconds

private val logger = LoggerFactory.getLogger("com.lithylabs.allies.Application")

fun main() {
    embeddedServer(Netty, port = SERVER_PORT, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

fun Application.module() {
    module(defaultGameServiceEndpoint())
}

fun Application.module(gameServiceEndpoint: GameServiceEndpoint) {
    routing {
        get("/") {
            call.respondText("Allies server")
        }
        options("/game") {
            call.respondEndpoint(gameServiceEndpoint.handle(call.toEndpointRequest(body = null)))
        }
        post("/game") {
            delay(Random.nextLong(1000).milliseconds)
            call.respondEndpoint(gameServiceEndpoint.handle(call.toEndpointRequest(body = call.receiveText())))
        }
    }
}

private fun defaultGameServiceEndpoint(): GameServiceEndpoint =
    GameServiceEndpoint(logger = Slf4jGameRequestLogger(logger))

private fun ApplicationCall.toEndpointRequest(body: String?): GameEndpointRequest =
    GameEndpointRequest(
        body = body,
        method = request.httpMethod.value,
        path = request.path(),
        requestId = request.header("X-Request-Id").orEmpty().ifBlank { "ktor-${System.nanoTime()}" },
    )

private suspend fun ApplicationCall.respondEndpoint(response: GameEndpointResponse) {
    response.headers.forEach { (name, value) ->
        this.response.headers.append(name, value)
    }
    respondText(
        text = response.body,
        status = HttpStatusCode.fromValue(response.statusCode),
        contentType = ContentType.Application.Json,
    )
}

private class Slf4jGameRequestLogger(
    private val logger: Logger,
) : GameRequestLogger {
    override fun info(message: String) {
        logger.info(message)
    }

    override fun warn(message: String) {
        logger.warn(message)
    }

    override fun error(message: String, error: Throwable?) {
        if (error == null) {
            logger.error(message)
        } else {
            logger.error(message, error)
        }
    }
}

package com.lithylabs.allies

import com.lithylabs.allies.shared.*
import com.lithylabs.allies.shared.service.*
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.slf4j.*

private val logger = LoggerFactory.getLogger("com.lithylabs.allies.Application")

fun main() {
    embeddedServer(Netty, port = SERVER_PORT, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

fun Application.module() {
    module(GameServiceKtorHandler())
}

fun Application.module(gameServiceHandler: GameServiceKtorHandler) {
    routing {
        get("/") {
            call.respondText("Allies server")
        }
        options("/game") {
            call.addCorsHeaders()
            call.respondText("")
        }
        post("/game") {
            val requestId = call.request.header("X-Request-Id").orEmpty().ifBlank { "ktor-${System.nanoTime()}" }
            try {
                val request = gameServiceHandler.decodeRequest(call.receiveText())
                val response = gameServiceHandler.handle(request)
                call.addCorsHeaders()
                call.respondText(
                    text = gameServiceHandler.encodeResponse(response),
                    contentType = ContentType.Application.Json,
                )
            } catch (error: Throwable) {
                logger.error("Failed to handle /game request requestId={}", requestId, error)
                val errorResponse = gameServiceHandler.errorResponse(error, requestId)
                val statusCode = when (error) {
                    is ErrorCodeException -> error.errorCode.type.httpStatus
                    else -> ErrorCode.INTERNAL_SERVER_ERROR.type.httpStatus
                }
                call.addCorsHeaders()
                call.respondText(
                    text = gameServiceHandler.encodeError(errorResponse),
                    status = HttpStatusCode.fromValue(statusCode),
                    contentType = ContentType.Application.Json,
                )
            }
        }
    }
}

private fun ApplicationCall.addCorsHeaders() {
    response.headers.append(HttpHeaders.AccessControlAllowOrigin, "*")
    response.headers.append(HttpHeaders.AccessControlAllowHeaders, "Content-Type")
    response.headers.append(HttpHeaders.AccessControlAllowMethods, "OPTIONS,POST")
}

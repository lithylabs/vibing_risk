package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.service.ErrorType.*

enum class ErrorType(
    val httpStatus: Int,
) {
    User(460),
    Server(560),
}

enum class ErrorCode(
    val type: ErrorType,
    val description: String,
) {
    INVALID_JSON(User, "Request body must be valid JSON."),
    REQUEST_TYPE_MISSING(User, "Request body must include type."),
    REQUEST_BODY_NOT_OBJECT(User, "Request body must be a JSON object."),
    REQUEST_BODY_TYPE_MISMATCH(User, "Request body must match the declared type."),
    USERNAME_BLANK(User, "Username must not be blank."),
    PLAYER_LOGIN_REQUIRED(User, "Player {playerId} must log in before remote play."),
    PLAYER_NOT_IN_SETUP(User, "Player {playerId} is not part of setup {setupId}."),
    GAME_NOT_FOUND(User, "Game {gameId} was not found."),
    GAME_SETUP_NOT_FOUND(User, "Game setup {setupId} was not found."),
    STEP_GAME_MISMATCH(Server, "Step gameId {stepGameId} does not match {gameId}."),
    AWS_REGION_MISSING(Server, "AWS_REGION must be configured."),
    DYNAMODB_CREDENTIALS_INVALID(Server, "DynamoDB credentials are invalid. For local development, set DYNAMODB_ENDPOINT; for AWS, refresh or replace the AWS credentials."),
    GAME_TABLE_MISSING(Server, "GAME_TABLE_NAME must be configured."),
    GAME_STEP_TABLE_MISSING(Server, "GAME_STEP_TABLE_NAME must be configured."),
    GAME_SETUP_TABLE_MISSING(Server, "GAME_SETUP_TABLE_NAME must be configured."),
    PLAYER_TABLE_MISSING(Server, "PLAYER_TABLE_NAME must be configured."),
    INTERNAL_SERVER_ERROR(Server, "Request failed.");

    val code: String
        get() = name.lowercase()

    fun raise(vararg params: Pair<String, Any?>): Nothing {
        throw ErrorCodeException(this, params.toErrorParams())
    }

    fun renderMessage(params: Map<String, String>): String =
        params.entries.fold(description) { message, (key, value) ->
            message.replace("{$key}", value)
        }
}

class ErrorCodeException internal constructor(
    val errorCode: ErrorCode,
    val params: Map<String, String> = emptyMap(),
    cause: Throwable? = null,
) : RuntimeException(errorCode.renderMessage(params), cause)

fun Array<out Pair<String, Any?>>.toErrorParams(): Map<String, String> =
    associate { (key, value) -> key to value.toString() }

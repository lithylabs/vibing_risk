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
    GAME_INVALID_PLAYER_COUNT(User, "Player count must be between {min} and {max}, but received {actual}."),
    GAME_DUPLICATE_PLAYER_ID(User, "Player ids must be unique."),
    GAME_INVALID_INITIAL_TROOPS(User, "Player {playerId} owns {countryCount} countries, which exceeds the initial troop target of {initialTroops}."),
    GAME_INVALID_STARTING_TROOP_COUNT(User, "No starting troop count is defined for {playerCount} players."),
    GAME_INVALID_ACTION_PHASE(User, "{action} cannot be used during the {phase} phase."),
    GAME_INVALID_ACTION_INDEX(User, "Expected action index {expected}, but received {received}."),
    GAME_COUNTRY_NOT_FOUND(User, "Country {country} was not found."),
    GAME_COUNTRY_NOT_OWNED(User, "Player {playerId} does not own {country}."),
    GAME_COUNTRY_ALREADY_OWNED(User, "Player {playerId} already owns {country}."),
    GAME_SAME_COUNTRY(User, "Source and target countries must differ."),
    GAME_COUNTRIES_NOT_CONNECTED(User, "{sourceCountry} is not connected to {targetCountry}."),
    GAME_SOURCE_COUNTRY_MUST_KEEP_TROOP(User, "Source country must keep at least one troop."),
    GAME_ATTACKING_COUNTRY_MUST_KEEP_TROOP(User, "Attacking country must keep at least one troop."),
    GAME_CONQUERED_COUNTRY_MUST_RECEIVE_TROOP(User, "Conquered country must receive at least one troop."),
    GAME_NOT_ENOUGH_RESOURCES(User, "Not enough resources remain."),
    GAME_INVALID_DRAFT_TROOPS(User, "Cannot remove more troops than were drafted this phase."),
    GAME_ZERO_DRAFT_TROOPS(User, "Must adjust at least one troop."),
    GAME_INVALID_ATTACK_MOVE(User, "Attack move can only be adjusted immediately after a conquered attack or attack move adjustment."),
    GAME_INVALID_ATTACK_MOVE_TOTAL(User, "Moved and remaining troops must equal {movableTroops}."),
    GAME_FORTIFY_ALREADY_USED(User, "Can only fortify once per turn."),
    GAME_INVALID_FORTIFY_TROOPS(User, "Must fortify with at least one troop."),
    GAME_CARD_NOT_HELD(User, "Player {playerId} does not hold card {cardId}."),
    GAME_DUPLICATE_CARD_TRADE(User, "Cannot trade the same card more than once."),
    GAME_INVALID_CARD_TRADE(User, "Cards do not form a valid trade set."),
    GAME_DRAFT_RESOURCES_REMAIN(User, "Cannot end draft while resources remain."),
    GAME_FORCED_CARD_TRADE_REQUIRED(User, "Must trade cards before ending draft with {cardCount} or more cards."),
    GAME_NO_ACTIVE_PLAYERS(Server, "No active players remain."),
    GAME_CURRENT_PLAYER_NOT_FOUND(Server, "Current player {playerId} is not in player list."),
    GAME_AI_ACTION_LIMIT(Server, "AI processing exceeded {maxActions} actions."),
    GAME_CURRENT_PLAYER_NOT_AI(Server, "Current player {playerId} is not controlled by an AI."),
    ACTION_GAME_MISMATCH(Server, "Action gameId {actionGameId} does not match {gameId}."),
    GAME_PROGRESS_CONFLICT(Server, "Game {gameId} changed before action {actionIndex} could be saved."),
    AWS_REGION_MISSING(Server, "AWS_REGION must be configured."),
    DYNAMODB_CREDENTIALS_INVALID(Server, "DynamoDB credentials are invalid. For local development, set DYNAMODB_ENDPOINT; for AWS, refresh or replace the AWS credentials."),
    GAME_TABLE_MISSING(Server, "GAME_TABLE_NAME must be configured."),
    GAME_ACTION_TABLE_MISSING(Server, "GAME_ACTION_TABLE_NAME must be configured."),
    GAME_SETUP_TABLE_MISSING(Server, "GAME_SETUP_TABLE_NAME must be configured."),
    AI_MEMORY_TABLE_MISSING(Server, "AI_MEMORY_TABLE_NAME must be configured."),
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

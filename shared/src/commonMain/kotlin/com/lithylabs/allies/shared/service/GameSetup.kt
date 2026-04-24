package com.lithylabs.allies.shared.service

import kotlinx.serialization.*

@Serializable
data class GameSetup(
    val id: String,
    val status: GameSetupStatus,
    val players: List<GameSetupPlayer>,
    val createdAtEpochMillis: Long,
    val startedGameId: String? = null,
    val gamePlayerAssignments: Map<String, Int> = emptyMap(),
)

@Serializable
data class GameSetupPlayer(
    val id: String,
    val name: String,
)

@Serializable
enum class GameSetupStatus {
    Waiting,
    Started,
}

@Serializable
data class PlayCancelResult(
    val setupDeleted: Boolean,
)

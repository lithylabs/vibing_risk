package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import kotlinx.serialization.*

interface AiMemoryStore {
    fun getMemory(
        gameId: String,
        playerId: String,
    ): AiMemory?

    fun saveMemory(
        gameId: String,
        playerId: String,
        memory: AiMemory,
    )
}

@Serializable
data class AiMemoryEntity(
    val memoryId: String,
    val gameId: String,
    val playerId: String,
    val memoryType: String,
    val memoryJson: String,
)

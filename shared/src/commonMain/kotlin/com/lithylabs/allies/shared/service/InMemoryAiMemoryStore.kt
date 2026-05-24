package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import kotlin.random.*

class InMemoryAiMemoryStore(
    private val nextMemoryId: () -> String = ::randomMemoryId,
) : AiMemoryStore {
    private val memoriesByGamePlayer = mutableMapOf<Pair<String, String>, StoredAiMemory>()

    override fun getMemory(
        gameId: String,
        playerId: String,
    ): AiMemory? =
        memoriesByGamePlayer[gameId to playerId]?.memory

    override fun saveMemory(
        gameId: String,
        playerId: String,
        memory: AiMemory,
    ) {
        val key = gameId to playerId
        val memoryId = memoriesByGamePlayer[key]?.memoryId ?: nextMemoryId()
        memoriesByGamePlayer[key] = StoredAiMemory(
            memoryId = memoryId,
            memory = memory,
        )
    }

    private data class StoredAiMemory(
        val memoryId: String,
        val memory: AiMemory,
    )
}

private fun randomMemoryId(): String {
    val bytes = Random.nextBytes(16)
    bytes[6] = ((bytes[6].toInt() and 0x0f) or 0x40).toByte()
    bytes[8] = ((bytes[8].toInt() and 0x3f) or 0x80).toByte()
    return buildString(36) {
        bytes.forEachIndexed { index, byte ->
            if (index == 4 || index == 6 || index == 8 || index == 10) {
                append('-')
            }
            val value = byte.toInt() and 0xff
            append((value / 16).toString(16))
            append((value % 16).toString(16))
        }
    }
}

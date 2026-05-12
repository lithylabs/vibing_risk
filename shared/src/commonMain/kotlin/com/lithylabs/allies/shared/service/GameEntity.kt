package com.lithylabs.allies.shared.service

import kotlinx.serialization.*

/**
 * The persisted game aggregate metadata.
 *
 * Game state is owned by the persisted step timeline.
 */
@Serializable
data class GameEntity(
    val id: String,
    val lastActionIndex: Int,
)

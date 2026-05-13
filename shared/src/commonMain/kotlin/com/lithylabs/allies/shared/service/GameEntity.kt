package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlinx.serialization.*

/**
 * The persisted game aggregate.
 *
 * [currentGameState] is the authoritative latest state. The action table stores the
 * ordered history needed for replay and client updates.
 */
@Serializable
data class GameEntity(
    val id: String,
    val lastActionIndex: Int,
    val initialGameState: GameState,
    val currentGameState: GameState,
)

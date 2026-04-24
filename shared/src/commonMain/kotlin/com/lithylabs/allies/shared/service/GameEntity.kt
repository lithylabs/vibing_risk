package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlinx.serialization.*

/**
 * The persisted game aggregate metadata and current snapshot.
 */
@Serializable
data class GameEntity(
    val id: String,
    val mapConfig: MapConfig,
    val initialGameState: GameState,
    val currentGameState: GameState,
    val nextActionIndex: Int,
) {
    val gameState: GameState
        get() = currentGameState
}

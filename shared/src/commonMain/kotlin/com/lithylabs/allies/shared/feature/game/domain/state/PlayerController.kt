package com.lithylabs.allies.shared.feature.game.domain.state

import com.lithylabs.allies.shared.feature.game.domain.ai.*
import kotlinx.serialization.*

@Suppress("RemoveRedundantQualifierName")
@Serializable
enum class PlayerController(
    val displayName: String,
    val ai: Ai?,
) {
    Human("Human", null),
    RandomAi("Random AI", com.lithylabs.allies.shared.feature.game.domain.ai.RandomAi),
    ContinentAi("Continent AI", com.lithylabs.allies.shared.feature.game.domain.ai.ContinentAi);

    fun isHuman(): Boolean = ai == null

    fun isAi(): Boolean = ai != null
}

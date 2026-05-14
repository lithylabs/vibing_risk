package com.lithylabs.allies.shared.feature.game.domain.state

import com.lithylabs.allies.shared.feature.game.domain.ai.*
import kotlinx.serialization.*

@Suppress("RemoveRedundantQualifierName")
@Serializable
enum class PlayerController(
    val ai: Ai?,
) {
    Human(null),
    RandomAi(com.lithylabs.allies.shared.feature.game.domain.ai.RandomAi),
    JeffreyAi(com.lithylabs.allies.shared.feature.game.domain.ai.JeffreyAi);

    fun isHuman(): Boolean = ai == null

    fun isAi(): Boolean = ai != null
}

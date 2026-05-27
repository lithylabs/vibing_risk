package com.lithylabs.allies.shared.feature.game.domain.state

import com.lithylabs.allies.shared.feature.game.domain.ai.*
import kotlinx.serialization.*

@Suppress("RemoveRedundantQualifierName")
@Serializable
enum class PlayerController {
    Human,
    RandomAi,
    JeffreyAi;

    fun createAi(config: AiConfig): Ai? =
        when (this) {
            Human -> null
            // RandomAi -> com.lithylabs.allies.shared.feature.game.domain.ai.RandomAi.create(config)
            RandomAi,
            JeffreyAi -> com.lithylabs.allies.shared.feature.game.domain.ai.JeffreyAi.create(config)
        }

    fun isHuman(): Boolean = this == Human

    fun isAi(): Boolean = !isHuman()
}

package com.lithylabs.allies.shared.service

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import kotlinx.serialization.*

data class SubmitActionResult(
    val playerAction: AppliedGameAction,
    val aiActions: List<AppliedGameAction>,
)

@Serializable
data class SubmitActionResponse(
    val update: PlayerGameUpdate,
    val rejected: Boolean = false,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    val errorParams: Map<String, String> = emptyMap(),
)

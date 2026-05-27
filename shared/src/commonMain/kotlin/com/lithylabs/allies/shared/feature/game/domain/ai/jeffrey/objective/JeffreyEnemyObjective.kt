package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

class JeffreyEnemyObjective(
    private val enemy: JeffreyEnemyPick?,
    private val unavailableReason: String,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyEnemyGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.NoAction
    override var statusReason: String? = enemy?.reason ?: unavailableReason

    override fun commentReason(session: JeffreyAiSession): String =
        enemy?.let { pick ->
            listOfNotNull(
                "reason=${pick.reason}",
                pick.targetContinentId?.let { "continent=$it" },
                pick.sourceCountryId?.let { "source=$it" },
                pick.targetCountryId?.let { "target=$it" },
            ).joinToString(", ")
        } ?: unavailableReason

    override fun commentDecision(session: JeffreyAiSession): String? =
        enemy?.playerId

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus = AiObjectiveStatus.NoAction
}

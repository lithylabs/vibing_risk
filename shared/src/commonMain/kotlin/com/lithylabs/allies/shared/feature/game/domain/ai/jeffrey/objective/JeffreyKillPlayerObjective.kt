package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

class JeffreyKillPlayerObjective(
    private val candidate: JeffreyKillCandidate?,
    reason: String,
) : AiObjective<JeffreyAiSession> {
    override val goal: AiGoal<JeffreyAiSession> = JeffreyKillGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = reason

    override fun commentReason(session: JeffreyAiSession): String =
        candidate?.let { candidate ->
            "totalCost=${candidate.totalCost}, paths=${candidate.paths.size}"
        } ?: statusReason.orEmpty()

    override fun commentDecision(session: JeffreyAiSession): String? =
        candidate?.killedPlayerId

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus =
        AiObjectiveStatus.NoAction
}

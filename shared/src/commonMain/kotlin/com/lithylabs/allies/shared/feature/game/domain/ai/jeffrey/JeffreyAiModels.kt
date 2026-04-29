package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.plan.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

class JeffreyAiSession(
    var memory: JeffreyAiMemory,
) {
    var context: JeffreyContext? = null
    var goals: List<JeffreyGoal> = emptyList()
    var plans: List<JeffreyPlan> = emptyList()
}

/**
 * Long-term storage for JeffreyStyleAi across turns and process runs.
 *
 * Only store information here when it must survive beyond the current turn.
 * Short-lived board analysis belongs in JeffreyContext, and current-turn intent
 * belongs in JeffreyPlan.
 */
data class JeffreyAiMemory(
    val playerId: Int,
    val lastKnownActionIndex: Int = 0,
)

/**
 * Current facts available to the AI for this turn/current board state.
 *
 * Context is rebuilt from the game state as the turn progresses. Store only facts that
 * are useful for goal creation, planning, or action creation.
 */
data class JeffreyContext(
    val phase: TurnPhase,
    val nextActionIndex: Int,
    val draftTroopsRemaining: Int,
    val ownedCountries: List<String>,
    val legalAttacks: List<JeffreyLegalAttack> = emptyList(),
)

data class JeffreyLegalAttack(
    val attackerCountry: String,
    val defenderCountry: String,
    val attackerTroops: Int,
    val defenderTroops: Int,
    val defenderPlayerId: Int,
)

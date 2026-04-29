package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.state.*

class JeffreyAiSession(
    var memory: JeffreyAiMemory,
) {
    var context: JeffreyContext? = null
    var goals: List<JeffreyGoal> = emptyList()
    var plan: JeffreyPlan? = null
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
 * Current-turn plan created from the latest memory, context, and goals.
 *
 * This is not persisted across turns. If the board changes enough that this plan
 * is no longer feasible, JeffreyStyleAi should create a new plan from the current
 * situation.
 */
class JeffreyPlan

/**
 * Strategic intent for the current turn.
 *
 * Goals are created from memory and context. They describe what the AI wants before
 * that intent is translated into concrete game actions.
 */
class JeffreyGoal

/**
 * Current facts available to the AI for this turn/current board state.
 *
 * Context is rebuilt from game state as the turn progresses. Store only facts that
 * are useful for goal creation, planning, or action creation.
 */
data class JeffreyContext(
    val phase: TurnPhase,
    val nextActionIndex: Int,
    val legalAttacks: List<JeffreyLegalAttack> = emptyList(),
)

data class JeffreyLegalAttack(
    val attackerCountry: String,
    val defenderCountry: String,
    val attackerTroops: Int,
    val defenderTroops: Int,
    val defenderPlayerId: Int,
)

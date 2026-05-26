package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

/**
 * Current facts available to Jeffrey's rule AI for this turn/current board state.
 */
class JeffreyAiContext(
    var phase: TurnPhase,
    var nextActionIndex: Int,
    var draftTroopsRemaining: Int = 0,
    var cardResourceGain: Int = 0,
    var playerConquered: Boolean = false,
    val tradeableCardIds: MutableList<String> = mutableListOf(),
    var attackActionsThisTurn: Int = 0,
    val countryStates: MutableMap<String, CountryState> = mutableMapOf(),
    val adjacentCountryIdsByCountry: MutableMap<String, Set<String>> = mutableMapOf(),
    val recentActions: MutableList<GameAction> = mutableListOf(),
    val ownedCountriesByPlayer: MutableMap<String, MutableList<String>> = mutableMapOf(),
    val legalAttacks: MutableList<AiLegalAttack> = mutableListOf(),
    val continentClaims: MutableList<JeffreyContinentClaim> = mutableListOf(),
    var pickedContinentClaim: JeffreyContinentClaim? = null,
    var pickedContinentCountryIds: Set<String> = emptySet(),
    var pickedKillCandidate: JeffreyKillCandidate? = null,
    var pickedEnemy: JeffreyEnemyPick? = null,
    val strandedGetCardTargets: MutableList<JeffreyStrandedGetCardTarget> = mutableListOf(),
    val failedStrandedGetCardTargetKeys: MutableSet<String> = mutableSetOf(),
    var desiredFortify: JeffreyDesiredFortify? = null,
)

data class AiLegalAttack(
    val attackerCountry: String,
    val defenderCountry: String,
    val attackerTroops: Int,
    val defenderTroops: Int,
    val defenderPlayerId: String,
)

data class JeffreyContinentClaim(
    val continentId: String,
    val playerId: String,
    val insideTroops: Int,
    val nearbyTroops: Int,
    val strongestOpponentInsideTroops: Int = 0,
    val troopsToConquer: Int = 0,
    val strength: Int,
    val isOwned: Boolean,
)

data class JeffreyKillCandidate(
    val killedPlayerId: String,
    val targetCountryIds: Set<String>,
    val rootCountryIds: Set<String>,
    val forest: AttackForest,
    val totalCost: Int,
    val buffer: Int,
    val cardValue: Int,
    val remainingTroopsAfterKill: Int,
    val rootPlans: List<JeffreyKillRootPlan>,
    val coveredCountryIds: Set<String>,
)

data class JeffreyKillRootPlan(
    val rootCountryId: String,
    val attackCost: Int,
    val currentTroops: Int,
    val requiredTroops: Int,
    val draftNeeded: Int,
)

data class JeffreyEnemyPick(
    val playerId: String,
    val reason: String,
    val targetContinentId: String? = null,
    val sourceCountryId: String? = null,
    val targetCountryId: String? = null,
)

data class JeffreyStrandedGetCardTarget(
    val attackerCountry: String,
    val defenderCountry: String,
    val attackerTroops: Int,
    val defenderTroops: Int,
) {
    val key: String
        get() = key(
            attackerCountry = attackerCountry,
            defenderCountry = defenderCountry,
        )

    companion object {
        fun key(
            attackerCountry: String,
            defenderCountry: String,
        ): String =
            "$attackerCountry->$defenderCountry"
    }
}

/**
 * Specific fortify request prepared by a non-fortify goal for the fortify phase.
 *
 * @property sourceCountryId owned country to move troops from.
 * @property targetCountryId connected owned country that should receive troops.
 * @property desiredTroops maximum troops the goal wants moved.
 * @property reason short diagnostic text for why the move was requested.
 */
data class JeffreyDesiredFortify(
    val sourceCountryId: String,
    val targetCountryId: String,
    val desiredTroops: Int,
    val reason: String,
)

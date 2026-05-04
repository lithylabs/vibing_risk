package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*

object GameLogic {
    val DEFAULT_PLAYER_IDS: List<String> = (0..5).map(Int::toString)
    const val MIN_PLAYERS = 2
    const val MAX_PLAYERS = 6
    const val DEFAULT_RESOURCE_GAIN = 3
    const val FORCED_CARD_TRADE_HAND_SIZE = 5
    private const val TRADED_CARD_COUNTRY_TROOP_BONUS = 2
    private val cardSymbols = listOf(
        RiskCardSymbol.Infantry,
        RiskCardSymbol.Cavalry,
        RiskCardSymbol.Artillery,
    )
    fun initializeBoard(
        mapConfig: MapConfig,
        players: List<PlayerState>,
        initialTroopsPerPlayer: Int = initialTroopsPerPlayer(players.size),
        random: Random,
    ): GameState {
        require(players.size >= MIN_PLAYERS) { "At least $MIN_PLAYERS players are required." }
        require(players.size <= MAX_PLAYERS) {
            "No more than $MAX_PLAYERS players are supported, but received ${players.size} players."
        }
        val playerIds = players.map(PlayerState::id)
        require(playerIds.distinct().size == playerIds.size) {
            "Player ids must be unique."
        }

        val countryIds = mapConfig.countries.map { it.id }
        val shuffledCountryIds = countryIds.shuffled(random)
        val countries = linkedMapOf<String, CountryState>()
        val ownedCountryIdsByPlayer = playerIds.associateWith { mutableListOf<String>() }
        shuffledCountryIds.forEachIndexed { index, countryId ->
            val ownerId = playerIds[index % playerIds.size]
            countries[countryId] = CountryState(
                ownerId = ownerId,
                troopCount = 1,
            )
            ownedCountryIdsByPlayer.getValue(ownerId) += countryId
        }

        playerIds.forEach { playerId ->
            val ownedCountryIds = ownedCountryIdsByPlayer.getValue(playerId)
            require(ownedCountryIds.size <= initialTroopsPerPlayer) {
                "Player $playerId owns ${ownedCountryIds.size} countries, which exceeds the initial troop target of $initialTroopsPerPlayer."
            }

            repeat(initialTroopsPerPlayer - ownedCountryIds.size) {
                val countryId = ownedCountryIds.random(random)
                val currentCountryState = countries.getValue(countryId)
                countries[countryId] = currentCountryState.copy(
                    troopCount = currentCountryState.troopCount + 1,
                )
            }
        }

        val firstPlayerId = playerIds.first()
        val resourceGain = calculateResourceGain(mapConfig, countries, firstPlayerId)
        return GameState(
            players = players,
            map = countries,
            turnIndex = 0,
            roundNumber = 1,
            currentPlayerId = firstPlayerId,
            phase = TurnPhase.Draft,
            playerResources = resourceGain,
            playerResourceGain = resourceGain,
            cardDeck = buildRiskCardDeck(countryIds).shuffled(random),
        )
    }

    fun initialActions(gameState: GameState): List<GameAction> = listOf(
        GameAction.StartGame(
            actionIndex = 0,
            playerId = gameState.currentPlayerId,
        ),
    )

    fun projectActions(
        initialGameState: GameState,
        actions: List<GameAction>,
    ): GameState {
        var gameState = initialGameState
        actions.forEach { action ->
            gameState = applyActionResult(gameState, action)
            gameState = applyActionSideEffect(gameState, action)
        }
        return gameState
    }

    fun initialTroopsPerPlayer(playerCount: Int): Int = when (playerCount) {
        2 -> 40
        3 -> 35
        4 -> 30
        5 -> 25
        6 -> 20
        else -> throw IllegalArgumentException("No starting troop count is defined for $playerCount players.")
    }

    fun projectCurrentState(gameState: GameState): GameState = gameState

    fun applyAction(
        gameState: GameState,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random = Random.Default,
        actionHistory: List<GameAction> = emptyList(),
    ): GameState = applyActionWithActions(
        gameState = gameState,
        mapConfig = mapConfig,
        action = action,
        random = random,
        actionHistory = actionHistory,
    ).gameState

    fun applyActionWithActions(
        gameState: GameState,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random = Random.Default,
        actionHistory: List<GameAction> = emptyList(),
    ): AppliedGameSteps {
        val currentState = projectCurrentState(gameState)
        val resolvedAction = resolveAction(gameState, actionHistory, currentState, mapConfig, action, random)
        validateActionIndex(currentState, resolvedAction)
        val projectedState = applyActionResult(gameState, resolvedAction)
        val updatedState = applyActionSideEffect(projectedState, resolvedAction)
        return AppliedGameSteps(
            steps = buildAppliedSteps(
                initialGameState = gameState,
                actions = emptyList(),
                finalAction = resolvedAction,
                finalGameState = updatedState,
            )
        )
    }

    fun endDraft(gameState: GameState): GameState {
        val actionIndex = gameState.nextActionIndex
        return applyAction(gameState, mapConfig = emptyMapConfig(), action = GameAction.EndDraft(actionIndex))
    }

    fun currentDraftTroopsByCountry(
        actions: List<GameAction>,
        currentState: GameView,
    ): Map<String, Int> {
        if (currentState.phase != TurnPhase.Draft) {
            return emptyMap()
        }

        val draftStartIndex = actions.indexOfLast { action ->
            when (action) {
                is GameAction.StartGame -> action.playerId == currentState.playerId
                is GameAction.EndTurn -> true
                is GameAction.AttackCountry -> action.resumedDraft
                else -> false
            }
        }
        val draftedTroopsByCountry = mutableMapOf<String, Int>()
        actions.drop((draftStartIndex + 1).coerceAtLeast(0))
            .filterIsInstance<GameAction.AdjustDraftTroops>()
            .forEach { action ->
                draftedTroopsByCountry[action.country] =
                    (draftedTroopsByCountry[action.country] ?: 0) + action.numberTroops
            }
        return draftedTroopsByCountry.filterValues { draftedTroops -> draftedTroops > 0 }
    }

    fun pendingFortifyTarget(actions: List<GameAction>): Pair<String, String>? {
        var pendingTarget: Pair<String, String>? = null
        actions.sinceLastTurnBoundary().forEach { action ->
            when (action) {
                is GameAction.TargetFortifyCountry -> pendingTarget = action.sourceCountry to action.targetCountry
                is GameAction.CancelFortify,
                is GameAction.FortifyCountry,
                is GameAction.EndTurn -> pendingTarget = null
                else -> Unit
            }
        }
        return pendingTarget
    }

    fun endAttack(gameState: GameState): GameState {
        val actionIndex = gameState.nextActionIndex
        return applyAction(gameState, mapConfig = emptyMapConfig(), action = GameAction.EndAttack(actionIndex))
    }

    fun endTurn(
        gameState: GameState,
        mapConfig: MapConfig = emptyMapConfig(),
        random: Random = Random.Default,
    ): GameState = endTurnWithActions(
        gameState = gameState,
        mapConfig = mapConfig,
        random = random,
    ).gameState

    fun endTurnWithActions(
        gameState: GameState,
        mapConfig: MapConfig = emptyMapConfig(),
        random: Random = Random.Default,
    ): AppliedGameSteps {
        val currentState = projectCurrentState(gameState)
        require(currentState.phase == TurnPhase.Fortify) { "Can only end turn during the fortify phase." }

        val cardAward = if (currentState.playerConquered) {
            drawCardForPlayer(gameState, currentState.currentPlayerId, random)
        } else {
            null
        }
        val completedMap = gameState.map.clearDraftedTroops()
        val (nextPlayerId, startsNextRound) = nextPlayerTurn(gameState.players.map(PlayerState::id), currentState.currentPlayerId, completedMap)
        val endTurnAction = GameAction.EndTurn(
            actionIndex = currentState.nextActionIndex,
            playerId = currentState.currentPlayerId,
            nextPlayerId = nextPlayerId,
            awardedCardId = cardAward?.card?.id,
        )
        validateActionIndex(currentState, endTurnAction)
        val completedState = applyActionResult(gameState, endTurnAction)
        val cardAwardedState = if (cardAward == null) {
            completedState
        } else {
            applyAwardCard(completedState, endTurnAction)
        }
        val nextRoundNumber = if (startsNextRound) {
            currentState.roundNumber + 1
        } else {
            currentState.roundNumber
        }
        val resourceGain = calculateResourceGain(mapConfig, completedMap, nextPlayerId)
        val nextStateBase = cardAwardedState.copy(
            map = completedMap,
            turnIndex = currentState.turnIndex + 1,
            roundNumber = nextRoundNumber,
            currentPlayerId = nextPlayerId,
            phase = TurnPhase.Draft,
            playerResources = resourceGain,
            playerResourceGain = resourceGain,
            playerFortified = false,
            playerConquered = false,
            nextActionIndex = currentState.nextActionIndex + 1,
        )
        return AppliedGameSteps(
            steps = buildAppliedSteps(
                initialGameState = gameState,
                actions = emptyList(),
                finalAction = endTurnAction,
                finalGameState = nextStateBase,
            )
        )
    }

    private fun buildAppliedSteps(
        initialGameState: GameState,
        actions: List<GameAction>,
        finalAction: GameAction,
        finalGameState: GameState,
    ): List<GameStep> {
        val projectedSteps = actions.mapIndexed { index, appliedAction ->
            GameStep(
                action = appliedAction,
                gameState = projectActions(
                    initialGameState = initialGameState,
                    actions = actions.take(index + 1),
                ),
            )
        }
        return projectedSteps + GameStep(
            action = finalAction,
            gameState = finalGameState,
        )
    }

    fun incorporateUpdate(
        gameState: GameState,
        update: GameStateUpdate,
    ): GameState {
        return gameState.copy(
            players = update.players.ifEmpty { gameState.players },
            map = update.map ?: gameState.map,
            turnIndex = update.turnIndex ?: gameState.turnIndex,
            roundNumber = update.roundNumber ?: gameState.roundNumber,
            currentPlayerId = update.currentPlayerId ?: gameState.currentPlayerId,
            phase = update.phase ?: gameState.phase,
            playerResources = update.resources ?: gameState.playerResources,
            playerResourceGain = update.resourceGain ?: gameState.playerResourceGain,
            cardDeck = update.cardDeck ?: gameState.cardDeck,
            cardDiscards = update.cardDiscards ?: gameState.cardDiscards,
            nextCardTradeBonus = update.nextCardTradeBonus ?: gameState.nextCardTradeBonus,
            nextActionIndex = update.nextActionIndex ?: gameState.nextActionIndex,
            playerFortified = update.hasFortifiedThisTurn ?: gameState.playerFortified,
            playerConquered = update.conqueredCountryThisTurn ?: gameState.playerConquered,
        )
    }

    fun currentPlayerCards(gameState: GameState): List<RiskCard> {
        val currentState = projectCurrentState(gameState)
        return gameState.player(currentState.currentPlayerId).cards
    }

    fun currentPlayerCards(gameView: GameView): List<RiskCard> = gameView.visibleCards

    fun canTradeCards(cards: List<RiskCard>): Boolean = cards.size == 3 && isValidTradeSet(cards)

    fun firstTradeableSet(cards: List<RiskCard>): List<RiskCard>? {
        for (firstIndex in 0 until cards.size - 2) {
            for (secondIndex in firstIndex + 1 until cards.size - 1) {
                for (thirdIndex in secondIndex + 1 until cards.size) {
                    val set = listOf(cards[firstIndex], cards[secondIndex], cards[thirdIndex])
                    if (canTradeCards(set)) {
                        return set
                    }
                }
            }
        }
        return null
    }

    fun nextTradeBonusAfter(currentBonus: Int): Int = when {
        currentBonus < 4 -> 4
        currentBonus < 12 -> currentBonus + 2
        currentBonus == 12 -> 15
        else -> currentBonus + 5
    }

    fun calculateResourceGain(
        countries: Map<String, CountryState>,
        playerId: String,
    ): Int = maxOf(DEFAULT_RESOURCE_GAIN, countries.values.count { it.ownerId == playerId } / 3)

    fun calculateResourceGain(
        mapConfig: MapConfig,
        countries: Map<String, CountryState>,
        playerId: String,
    ): Int = calculateResourceGain(countries, playerId) + MapLogic.continentBonus(mapConfig, countries, playerId)

    fun nextActionIndex(actionHistory: List<GameAction> = emptyList()): Int = actionHistory.size

    private fun resolveAction(
        gameState: GameState,
        actionHistory: List<GameAction>,
        currentState: GameState,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random,
    ): GameAction = when (action) {
        is GameAction.StartGame -> action

        is GameAction.AdjustDraftTroops -> {
            require(currentState.phase == TurnPhase.Draft) { "Troops can only be adjusted during the draft phase." }
            require(action.numberTroops != 0) { "Must adjust at least one troop." }
            val countryState = currentState.map.getValue(action.country)
            require(countryState.ownerId == currentState.currentPlayerId) { "Player ${currentState.currentPlayerId} does not own ${action.country}." }
            if (action.numberTroops > 0) {
                require(currentState.playerResources >= action.numberTroops) { "Not enough resources remain." }
            } else {
                val draftedTroops = countryState.draftedTroops
                require(draftedTroops >= -action.numberTroops) {
                    "Cannot remove more troops than were drafted this phase."
                }
            }
            action
        }

        is GameAction.TargetCountry -> {
            require(currentState.phase == TurnPhase.Attack) { "Countries can only be targeted during the attack phase." }
            requireCanAttack(currentState, mapConfig, action.sourceCountry, action.targetCountry)
            action
        }

        is GameAction.AttackCountry -> {
            require(currentState.phase == TurnPhase.Attack) { "Countries can only be attacked during the attack phase." }
            requireCanAttack(currentState, mapConfig, action.attackerCountry, action.defenderCountry)
            val attackerState = currentState.map.getValue(action.attackerCountry)
            val defenderState = currentState.map.getValue(action.defenderCountry)
            val availableAttackers = attackerState.troopCount - 1
            val combatResult = CombatHandler.getResult(
                attackerTotal = availableAttackers,
                defenderTotal = defenderState.troopCount,
                random = random,
            )
            val attackerLosses = if (combatResult.attackerWon) {
                combatResult.attackerLosses.coerceAtMost(availableAttackers - 1)
            } else {
                combatResult.attackerLosses
            }
            val resolvedAttack = GameAction.AttackCountry(
                actionIndex = action.actionIndex,
                attackerCountry = action.attackerCountry,
                defenderCountry = action.defenderCountry,
                attackerTroops = attackerState.troopCount,
                defenderTroops = defenderState.troopCount,
                availableAttackers = availableAttackers,
                combatTroops = availableAttackers,
                winProbability = combatResult.percentWin / 100.0,
                winRoll = combatResult.winRoll / 100.0,
                lossRoll = combatResult.lossRoll,
                attackerLosses = attackerLosses,
                defenderLosses = combatResult.defenderLosses,
                conquered = combatResult.attackerWon,
                movedTroops = if (combatResult.attackerWon) {
                    attackerState.troopCount - attackerLosses - 1
                } else {
                    0
                },
            )
            val transfer = eliminatedPlayerCardTransfer(gameState, currentState, resolvedAttack)
            resolvedAttack.copy(
                killedPlayerId = transfer?.defenderPlayerId,
                conquestCards = transfer?.transferredCardIds.orEmpty(),
                resumedDraft = transfer?.shouldResumeDraft == true,
            )
        }

        is GameAction.AdjustAttackMove -> {
            require(currentState.phase == TurnPhase.Attack) { "Conquered troops can only be moved during the attack phase." }
            val previousAttackMove = previousAttackMoveAction(actionHistory.lastOrNull(), action)
            require(previousAttackMove != null) {
                "Attack move can only be adjusted immediately after a conquered attack or attack move adjustment."
            }
            val movableTroops = previousAttackMove.remainingTroops + previousAttackMove.movedTroops
            require(action.remainingTroops >= 1) { "Attacking country must keep at least one troop." }
            require(action.movedTroops >= 1) { "Conquered country must receive at least one troop." }
            require(action.remainingTroops + action.movedTroops == movableTroops) {
                "Moved and remaining troops must equal $movableTroops."
            }
            action
        }

        is GameAction.TargetFortifyCountry -> {
            require(currentState.phase == TurnPhase.Fortify) { "Countries can only be targeted for fortify during the fortify phase." }
            require(!currentState.playerFortified) { "Can only fortify once per turn." }
            requireCanFortify(currentState, mapConfig, action.sourceCountry, action.targetCountry)
            action
        }

        is GameAction.CancelFortify -> {
            require(currentState.phase == TurnPhase.Fortify) { "Can only cancel fortify during the fortify phase." }
            action
        }

        is GameAction.FortifyCountry -> {
            require(currentState.phase == TurnPhase.Fortify) { "Countries can only be fortified during the fortify phase." }
            require(action.numberTroops > 0) { "Must fortify with at least one troop." }
            require(!currentState.playerFortified) { "Can only fortify once per turn." }
            val sourceState = requireCanFortify(currentState, mapConfig, action.sourceCountry, action.targetCountry)
            require(sourceState.troopCount > action.numberTroops) { "Source country must keep at least one troop." }
            action
        }

        is GameAction.TradeCards -> {
            require(currentState.phase == TurnPhase.Draft) { "Cards can only be traded during the draft phase." }
            val hand = gameState.player(currentState.currentPlayerId).cards
            val tradedCards = action.cardIds.map { cardId ->
                hand.firstOrNull { it.id == cardId } ?: throw IllegalArgumentException("Player ${currentState.currentPlayerId} does not hold card $cardId.")
            }
            require(action.cardIds.distinct().size == action.cardIds.size) { "Cannot trade the same card more than once." }
            require(isValidTradeSet(tradedCards)) { "Cards do not form a valid trade set." }
            action.copy(troopBonus = gameState.nextCardTradeBonus)
        }

        is GameAction.EndDraft -> {
            require(currentState.phase == TurnPhase.Draft) { "Can only end draft during the draft phase." }
            require(currentState.playerResources == 0) { "Cannot end draft while resources remain." }
            require(gameState.player(currentState.currentPlayerId).cards.size < FORCED_CARD_TRADE_HAND_SIZE) {
                "Must trade cards before ending draft with $FORCED_CARD_TRADE_HAND_SIZE or more cards."
            }
            action
        }

        is GameAction.EndAttack -> {
            require(currentState.phase == TurnPhase.Attack) { "Can only end attack during the attack phase." }
            action
        }

        is GameAction.EndTurn -> {
            require(currentState.phase == TurnPhase.Fortify) { "Can only end turn during the fortify phase." }
            action
        }
    }

    private fun applyActionResult(
        gameState: GameState,
        action: GameAction,
    ): GameState {
        val appliedState = when (action) {
        is GameAction.StartGame -> gameState

        is GameAction.AdjustDraftTroops -> gameState.copy(
            map = gameState.map.updatedCountry(action.country) {
                it.copy(
                    troopCount = it.troopCount + action.numberTroops,
                    draftedTroops = it.draftedTroops + action.numberTroops,
                )
            },
            playerResources = gameState.playerResources - action.numberTroops,
        )

        is GameAction.TargetCountry -> gameState

        is GameAction.AttackCountry -> gameState.copy(
            map = gameState.map
                .updatedCountry(action.attackerCountry) {
                    it.copy(troopCount = action.attackerTroops - action.attackerLosses - action.movedTroops)
                }
                .updatedCountry(action.defenderCountry) {
                    if (action.conquered) {
                        it.copy(
                            ownerId = gameState.map.getValue(action.attackerCountry).ownerId,
                            troopCount = action.movedTroops,
                        )
                    } else {
                        it.copy(troopCount = action.defenderTroops - action.defenderLosses)
                    }
                },
            phase = if (action.resumedDraft) TurnPhase.Draft else gameState.phase,
            playerConquered = gameState.playerConquered || action.conquered,
        )
            .let { state -> if (action.resumedDraft) state.clearDraftedTroops() else state }

        is GameAction.AdjustAttackMove -> {
            gameState.copy(
                map = gameState.map
                    .updatedCountry(action.attackerCountry) {
                        it.copy(troopCount = action.remainingTroops)
                    }
                    .updatedCountry(action.defenderCountry) {
                        it.copy(troopCount = action.movedTroops)
                    },
            )
        }

        is GameAction.TargetFortifyCountry -> gameState

        is GameAction.CancelFortify -> gameState

        is GameAction.FortifyCountry -> gameState.copy(
            map = gameState.map
                .updatedCountry(action.sourceCountry) {
                    it.copy(troopCount = it.troopCount - action.numberTroops)
                }
                .updatedCountry(action.targetCountry) {
                    it.copy(troopCount = it.troopCount + action.numberTroops)
                },
            playerFortified = true,
        )

        is GameAction.TradeCards -> gameState
            .applyTradedCountryTroopBonus(action)
            .copy(playerResources = gameState.playerResources + action.troopBonus)

        is GameAction.EndDraft -> gameState.copy(
            phase = TurnPhase.Attack,
            map = gameState.map.clearDraftedTroops(),
        )

        is GameAction.EndAttack -> gameState.copy(
            phase = TurnPhase.Fortify,
        )

        is GameAction.EndTurn -> gameState
        }
        return appliedState.copy(nextActionIndex = gameState.nextActionIndex + 1)
    }

    private fun applyActionSideEffect(
        gameState: GameState,
        action: GameAction,
    ): GameState = when (action) {
        is GameAction.TradeCards -> applyTradeToCardState(gameState, gameState.currentPlayerId, action)
        is GameAction.AttackCountry -> applyConquestCardTransfer(gameState, action)
        is GameAction.EndTurn -> applyAwardCard(gameState, action)
        else -> gameState
    }

    private fun validateActionIndex(
        currentState: GameState,
        action: GameAction,
    ) {
        require(action.actionIndex == currentState.nextActionIndex) {
            "Expected action index ${currentState.nextActionIndex}, but received ${action.actionIndex}."
        }
    }

    private data class AttackMove(
        val remainingTroops: Int,
        val movedTroops: Int,
    )

    private fun previousAttackMoveAction(
        previousAction: GameAction?,
        action: GameAction.AdjustAttackMove,
    ): AttackMove? = when (previousAction) {
        is GameAction.AttackCountry ->
            if (
                previousAction.conquered &&
                previousAction.attackerCountry == action.attackerCountry &&
                previousAction.defenderCountry == action.defenderCountry
            ) {
                AttackMove(
                    remainingTroops = previousAction.attackerTroops - previousAction.attackerLosses - previousAction.movedTroops,
                    movedTroops = previousAction.movedTroops,
                )
            } else {
                null
            }

        is GameAction.AdjustAttackMove ->
            if (
                previousAction.attackerCountry == action.attackerCountry &&
                previousAction.defenderCountry == action.defenderCountry
            ) {
                AttackMove(
                    remainingTroops = previousAction.remainingTroops,
                    movedTroops = previousAction.movedTroops,
                )
            } else {
                null
            }

        else -> null
    }

    private fun buildRiskCardDeck(countryIds: List<String>): List<RiskCard> =
        countryIds.mapIndexed { index, countryId ->
            RiskCard(
                id = "country:$countryId",
                symbol = cardSymbols[index % cardSymbols.size],
                countryId = countryId,
            )
        } + listOf(
            RiskCard(id = "wild:0", symbol = RiskCardSymbol.Wild),
            RiskCard(id = "wild:1", symbol = RiskCardSymbol.Wild),
        )

    private fun applyTradeToCardState(
        gameState: GameState,
        playerId: String,
        action: GameAction.TradeCards,
    ): GameState {
        val tradedCardIds = action.cardIds.toSet()
        val hand = gameState.player(playerId).cards
        val tradedCards = hand.filter { it.id in tradedCardIds }
        return gameState.copy(
            players = gameState.players.updatePlayer(playerId) {
                it.copy(cards = hand.filterNot { card -> card.id in tradedCardIds })
            },
            cardDiscards = gameState.cardDiscards + tradedCards,
            nextCardTradeBonus = nextTradeBonusAfter(action.troopBonus),
        )
    }

    private fun GameState.applyTradedCountryTroopBonus(action: GameAction.TradeCards): GameState {
        val tradedCardIds = action.cardIds.toSet()
        val tradedCountryIds = player(currentPlayerId).cards
            .filter { card -> card.id in tradedCardIds }
            .mapNotNull(RiskCard::countryId)

        val updatedMap = tradedCountryIds.fold(map) { updatedCountries, countryId ->
            val country = updatedCountries[countryId]
            if (country?.ownerId == currentPlayerId) {
                updatedCountries.updatedCountry(countryId) {
                    it.copy(troopCount = it.troopCount + TRADED_CARD_COUNTRY_TROOP_BONUS)
                }
            } else {
                updatedCountries
            }
        }
        return copy(map = updatedMap)
    }

    private data class EliminatedPlayerCardTransfer(
        val attackerPlayerId: String,
        val defenderPlayerId: String,
        val transferredCardIds: List<String>,
        val shouldResumeDraft: Boolean,
    )

    private fun eliminatedPlayerCardTransfer(
        gameState: GameState,
        currentState: GameState,
        action: GameAction.AttackCountry,
    ): EliminatedPlayerCardTransfer? {
        if (!action.conquered) return null

        val attackerPlayerId = currentState.map.getValue(action.attackerCountry).ownerId
        val defenderPlayerId = currentState.map.getValue(action.defenderCountry).ownerId
        val projectedState = applyActionResult(
            gameState = gameState.copy(
                map = currentState.map,
                phase = currentState.phase,
                playerResources = currentState.playerResources,
            ),
            action = action,
        )
        if (projectedState.map.values.any { it.ownerId == defenderPlayerId }) {
            return null
        }

        val attackerCards = gameState.player(attackerPlayerId).cards
        val defenderCards = gameState.player(defenderPlayerId).cards
        if (defenderCards.isEmpty()) {
            return null
        }

        return EliminatedPlayerCardTransfer(
            attackerPlayerId = attackerPlayerId,
            defenderPlayerId = defenderPlayerId,
            transferredCardIds = defenderCards.map { it.id },
            shouldResumeDraft = attackerCards.size + defenderCards.size >= FORCED_CARD_TRADE_HAND_SIZE,
        )
    }

    private fun applyConquestCardTransfer(
        gameState: GameState,
        action: GameAction.AttackCountry,
    ): GameState {
        val defenderPlayerId = action.killedPlayerId ?: return gameState
        if (action.conquestCards.isEmpty()) {
            return gameState
        }

        val attackerPlayerId = gameState.map.getValue(action.defenderCountry).ownerId
        val transferredCardIds = action.conquestCards.toSet()
        val attackerCards = gameState.player(attackerPlayerId).cards
        val defenderCards = gameState.player(defenderPlayerId).cards
        val transferredCards = defenderCards.filter { it.id in transferredCardIds }
        return gameState.copy(
            players = gameState.players
                .updatePlayer(attackerPlayerId) { it.copy(cards = attackerCards + transferredCards) }
                .updatePlayer(defenderPlayerId) {
                    it.copy(cards = defenderCards.filterNot { card -> card.id in transferredCardIds })
                },
        )
    }

    private fun applyAwardCard(
        gameState: GameState,
        action: GameAction.EndTurn,
    ): GameState {
        val cardId = action.awardedCardId ?: return gameState
        val card = gameState.cardDeck.firstOrNull { it.id == cardId }
            ?: gameState.cardDiscards.firstOrNull { it.id == cardId }
            ?: return gameState
        val awardedHand = gameState.player(action.playerId).cards + card
        return gameState.copy(
            cardDeck = gameState.cardDeck.filterNot { it.id == cardId },
            cardDiscards = gameState.cardDiscards.filterNot { it.id == cardId },
            players = gameState.players.updatePlayer(action.playerId) {
                it.copy(cards = awardedHand)
            },
        )
    }

    private data class CardAward(
        val gameState: GameState,
        val card: RiskCard,
    )

    private fun drawCardForPlayer(
        gameState: GameState,
        playerId: String,
        random: Random,
    ): CardAward? {
        val deck = if (gameState.cardDeck.isNotEmpty()) {
            gameState.cardDeck
        } else {
            gameState.cardDiscards.shuffled(random)
        }
        if (deck.isEmpty()) {
            return null
        }

        val drawnCard = deck.first()
        val recycledDiscards = if (gameState.cardDeck.isEmpty()) emptyList() else gameState.cardDiscards
        return CardAward(
            gameState = gameState.copy(
                cardDeck = deck.drop(1),
                cardDiscards = recycledDiscards,
                players = gameState.players.updatePlayer(playerId) {
                    it.copy(cards = it.cards + drawnCard)
                },
            ),
            card = drawnCard,
        )
    }

    private fun List<PlayerState>.updatePlayer(
        playerId: String,
        update: (PlayerState) -> PlayerState,
    ): List<PlayerState> =
        map { player ->
            if (player.id == playerId) update(player) else player
        }

    private fun isValidTradeSet(cards: List<RiskCard>): Boolean {
        if (cards.size != 3) {
            return false
        }
        val nonWildSymbols = cards
            .map { it.symbol }
            .filterNot { it == RiskCardSymbol.Wild }
        return nonWildSymbols.distinct().size <= 1 || nonWildSymbols.distinct().size == nonWildSymbols.size
    }

    private fun requireCanAttack(
        currentState: GameState,
        mapConfig: MapConfig,
        sourceCountry: String,
        targetCountry: String,
    ) {
        val sourceState = currentState.map.getValue(sourceCountry)
        val targetState = currentState.map.getValue(targetCountry)
        require(sourceState.ownerId == currentState.currentPlayerId) { "Player ${currentState.currentPlayerId} does not own $sourceCountry." }
        require(targetState.ownerId != currentState.currentPlayerId) { "Player ${currentState.currentPlayerId} already owns $targetCountry." }
        require(sourceCountry != targetCountry) { "Source and target countries must differ." }
        require(MapLogic.areAdjacent(mapConfig, sourceCountry, targetCountry)) { "$sourceCountry is not connected to $targetCountry." }
        require(sourceState.troopCount > 1) { "Source country must keep at least one troop." }
    }

    private fun requireCanFortify(
        currentState: GameState,
        mapConfig: MapConfig,
        sourceCountry: String,
        targetCountry: String,
    ): CountryState {
        val sourceState = currentState.map.getValue(sourceCountry)
        val targetState = currentState.map.getValue(targetCountry)
        require(sourceState.ownerId == currentState.currentPlayerId) { "Player ${currentState.currentPlayerId} does not own $sourceCountry." }
        require(targetState.ownerId == currentState.currentPlayerId) { "Player ${currentState.currentPlayerId} does not own $targetCountry." }
        require(sourceCountry != targetCountry) { "Source and target countries must differ." }
        val connectedOwnedCountryIds = MapLogic.connectedOwnedCountryIds(
            mapConfig = mapConfig,
            countries = currentState.map,
            sourceCountry = sourceCountry,
        )
        require(targetCountry in connectedOwnedCountryIds) { "$sourceCountry is not connected to $targetCountry." }
        return sourceState
    }

    private fun nextPlayerTurn(
        playerIds: List<String>,
        currentPlayerId: String,
        map: Map<String, CountryState>,
    ): Pair<String, Boolean> {
        val activePlayerIds = playerIds.filter { playerId ->
            map.values.any { it.ownerId == playerId }
        }
        require(activePlayerIds.isNotEmpty()) { "No active players remain." }
        val currentPlayerIndex = playerIds.indexOf(currentPlayerId)
        require(currentPlayerIndex >= 0) { "Current player is not in player list." }

        for (offset in 1..playerIds.size) {
            val nextPlayerIndex = (currentPlayerIndex + offset) % playerIds.size
            val nextPlayerId = playerIds[nextPlayerIndex]
            if (nextPlayerId in activePlayerIds) {
                return nextPlayerId to (nextPlayerIndex <= currentPlayerIndex)
            }
        }

        error("No active players found in player list.")
    }

    private fun List<GameAction>.sinceLastTurnBoundary(): List<GameAction> =
        drop(indexOfLast { it is GameAction.StartGame || it is GameAction.EndTurn }.coerceAtLeast(0))

    private fun emptyMapConfig() = MapConfig(
        width = 0.0,
        height = 0.0,
        countries = emptyList(),
    )

    private fun Map<String, CountryState>.updatedCountry(
        countryId: String,
        update: (CountryState) -> CountryState,
    ): Map<String, CountryState> = toMutableMap().also {
        it[countryId] = update(getValue(countryId))
    }

    private fun GameState.clearDraftedTroops(): GameState =
        copy(map = map.clearDraftedTroops())

    private fun Map<String, CountryState>.clearDraftedTroops(): Map<String, CountryState> =
        mapValues { (_, country) ->
            if (country.draftedTroops == 0) country else country.copy(draftedTroops = 0)
        }
}

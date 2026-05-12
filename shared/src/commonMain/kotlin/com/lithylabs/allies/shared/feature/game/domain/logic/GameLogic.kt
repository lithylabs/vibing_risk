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
        initialTroopsPerPlayer: Int = 0,
        random: Random,
    ): GameState {
        if (players.size !in MIN_PLAYERS..MAX_PLAYERS) {
            ErrorCode.GAME_INVALID_PLAYER_COUNT.raise(
                "min" to MIN_PLAYERS,
                "max" to MAX_PLAYERS,
                "actual" to players.size,
            )
        }
        val playerIds = players.map(PlayerState::id)
        if (playerIds.distinct().size != playerIds.size) {
            ErrorCode.GAME_DUPLICATE_PLAYER_ID.raise()
        }
        val resolvedInitialTroopsPerPlayer = initialTroopsPerPlayer.takeIf { it > 0 }
            ?: initialTroopsPerPlayer(players.size)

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
            if (ownedCountryIds.size > resolvedInitialTroopsPerPlayer) {
                ErrorCode.GAME_INVALID_INITIAL_TROOPS.raise(
                    "playerId" to playerId,
                    "countryCount" to ownedCountryIds.size,
                    "initialTroops" to resolvedInitialTroopsPerPlayer,
                )
            }

            repeat(resolvedInitialTroopsPerPlayer - ownedCountryIds.size) {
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
        else -> ErrorCode.GAME_INVALID_STARTING_TROOP_COUNT.raise("playerCount" to playerCount)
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
        validateActionEnvelope(currentState, action)
        validateActionRules(gameState, actionHistory, currentState, mapConfig, action)
        val resolvedAction = resolveAction(gameState, currentState, action, random)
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
        requirePhase(currentState, TurnPhase.Fortify, "EndTurn")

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
        validateActionEnvelope(currentState, endTurnAction)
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

    private fun validateActionRules(
        gameState: GameState,
        actionHistory: List<GameAction>,
        currentState: GameState,
        mapConfig: MapConfig,
        action: GameAction,
    ) {
        when (action) {
            is GameAction.StartGame -> Unit

            is GameAction.AdjustDraftTroops -> {
                requirePhase(currentState, TurnPhase.Draft, "AdjustDraftTroops")
                if (action.numberTroops == 0) {
                    ErrorCode.GAME_ZERO_DRAFT_TROOPS.raise()
                }
                val countryState = currentState.requireCountry(action.country)
                requireCountryOwnedByCurrentPlayer(currentState, action.country, countryState)
                if (action.numberTroops > 0) {
                    if (currentState.playerResources < action.numberTroops) {
                        ErrorCode.GAME_NOT_ENOUGH_RESOURCES.raise()
                    }
                } else {
                    val draftedTroops = countryState.draftedTroops
                    if (draftedTroops < -action.numberTroops) {
                        ErrorCode.GAME_INVALID_DRAFT_TROOPS.raise()
                    }
                }
            }

            is GameAction.TargetCountry -> {
                requirePhase(currentState, TurnPhase.Attack, "TargetCountry")
                requireCanAttack(currentState, mapConfig, action.sourceCountry, action.targetCountry)
            }

            is GameAction.AttackCountry -> {
                requirePhase(currentState, TurnPhase.Attack, "AttackCountry")
                requireCanAttack(currentState, mapConfig, action.attackerCountry, action.defenderCountry)
            }

            is GameAction.AdjustAttackMove -> {
                requirePhase(currentState, TurnPhase.Attack, "AdjustAttackMove")
                val previousAttackMove = previousAttackMoveAction(actionHistory.lastOrNull(), action)
                if (previousAttackMove == null) {
                    ErrorCode.GAME_INVALID_ATTACK_MOVE.raise()
                }
                val movableTroops = previousAttackMove.remainingTroops + previousAttackMove.movedTroops
                if (action.remainingTroops < 1) {
                    ErrorCode.GAME_ATTACKING_COUNTRY_MUST_KEEP_TROOP.raise()
                }
                if (action.movedTroops < 1) {
                    ErrorCode.GAME_CONQUERED_COUNTRY_MUST_RECEIVE_TROOP.raise()
                }
                if (action.remainingTroops + action.movedTroops != movableTroops) {
                    ErrorCode.GAME_INVALID_ATTACK_MOVE_TOTAL.raise("movableTroops" to movableTroops)
                }
            }

            is GameAction.TargetFortifyCountry -> {
                requirePhase(currentState, TurnPhase.Fortify, "TargetFortifyCountry")
                requireFortifyAvailable(currentState)
                requireCanFortify(currentState, mapConfig, action.sourceCountry, action.targetCountry)
            }

            is GameAction.CancelFortify -> {
                requirePhase(currentState, TurnPhase.Fortify, "CancelFortify")
            }

            is GameAction.FortifyCountry -> {
                requirePhase(currentState, TurnPhase.Fortify, "FortifyCountry")
                if (action.numberTroops <= 0) {
                    ErrorCode.GAME_INVALID_FORTIFY_TROOPS.raise()
                }
                requireFortifyAvailable(currentState)
                val sourceState = requireCanFortify(currentState, mapConfig, action.sourceCountry, action.targetCountry)
                if (sourceState.troopCount <= action.numberTroops) {
                    ErrorCode.GAME_SOURCE_COUNTRY_MUST_KEEP_TROOP.raise()
                }
            }

            is GameAction.TradeCards -> {
                requirePhase(currentState, TurnPhase.Draft, "TradeCards")
                val hand = gameState.player(currentState.currentPlayerId).cards
                val tradedCards = action.cardIds.map { cardId ->
                    hand.firstOrNull { it.id == cardId }
                        ?: ErrorCode.GAME_CARD_NOT_HELD.raise(
                            "playerId" to currentState.currentPlayerId,
                            "cardId" to cardId,
                        )
                }
                if (action.cardIds.distinct().size != action.cardIds.size) {
                    ErrorCode.GAME_DUPLICATE_CARD_TRADE.raise()
                }
                if (!isValidTradeSet(tradedCards)) {
                    ErrorCode.GAME_INVALID_CARD_TRADE.raise()
                }
            }

            is GameAction.EndDraft -> {
                requirePhase(currentState, TurnPhase.Draft, "EndDraft")
                if (currentState.playerResources != 0) {
                    ErrorCode.GAME_DRAFT_RESOURCES_REMAIN.raise()
                }
                if (gameState.player(currentState.currentPlayerId).cards.size >= FORCED_CARD_TRADE_HAND_SIZE) {
                    ErrorCode.GAME_FORCED_CARD_TRADE_REQUIRED.raise(
                        "cardCount" to FORCED_CARD_TRADE_HAND_SIZE,
                    )
                }
            }

            is GameAction.EndAttack -> {
                requirePhase(currentState, TurnPhase.Attack, "EndAttack")
            }

            is GameAction.EndTurn -> {
                requirePhase(currentState, TurnPhase.Fortify, "EndTurn")
            }
        }
    }

    private fun resolveAction(
        gameState: GameState,
        currentState: GameState,
        action: GameAction,
        random: Random,
    ): GameAction {
        val action = when (action) {
            is GameAction.AttackCountry -> {
                val attackerState = currentState.requireCountry(action.attackerCountry)
                val defenderState = currentState.requireCountry(action.defenderCountry)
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

            is GameAction.TradeCards -> {
                action.copy(troopBonus = gameState.nextCardTradeBonus)
            }

            else -> action
        }
        println("Resolved action: $action")
        return action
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

    private fun validateActionEnvelope(
        currentState: GameState,
        action: GameAction,
    ) {
        if (action.actionIndex != currentState.nextActionIndex) {
            ErrorCode.GAME_INVALID_ACTION_INDEX.raise(
                "expected" to currentState.nextActionIndex,
                "received" to action.actionIndex,
            )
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
        val sourceState = currentState.requireCountry(sourceCountry)
        val targetState = currentState.requireCountry(targetCountry)
        requireCountryOwnedByCurrentPlayer(currentState, sourceCountry, sourceState)
        if (targetState.ownerId == currentState.currentPlayerId) {
            ErrorCode.GAME_COUNTRY_ALREADY_OWNED.raise(
                "playerId" to currentState.currentPlayerId,
                "country" to targetCountry,
            )
        }
        requireDifferentCountries(sourceCountry, targetCountry)
        requireConnectedCountries(mapConfig, sourceCountry, targetCountry)
        if (sourceState.troopCount <= 1) {
            ErrorCode.GAME_SOURCE_COUNTRY_MUST_KEEP_TROOP.raise()
        }
    }

    private fun requireCanFortify(
        currentState: GameState,
        mapConfig: MapConfig,
        sourceCountry: String,
        targetCountry: String,
    ): CountryState {
        val sourceState = currentState.requireCountry(sourceCountry)
        val targetState = currentState.requireCountry(targetCountry)
        requireCountryOwnedByCurrentPlayer(currentState, sourceCountry, sourceState)
        requireCountryOwnedByCurrentPlayer(currentState, targetCountry, targetState)
        requireDifferentCountries(sourceCountry, targetCountry)
        val connectedOwnedCountryIds = MapLogic.connectedOwnedCountryIds(
            mapConfig = mapConfig,
            countries = currentState.map,
            sourceCountry = sourceCountry,
        )
        if (targetCountry !in connectedOwnedCountryIds) {
            ErrorCode.GAME_COUNTRIES_NOT_CONNECTED.raise(
                "sourceCountry" to sourceCountry,
                "targetCountry" to targetCountry,
            )
        }
        return sourceState
    }

    private fun requirePhase(
        currentState: GameState,
        expectedPhase: TurnPhase,
        action: String,
    ) {
        if (currentState.phase != expectedPhase) {
            ErrorCode.GAME_INVALID_ACTION_PHASE.raise(
                "action" to action,
                "phase" to currentState.phase,
            )
        }
    }

    private fun GameState.requireCountry(country: String): CountryState =
        map[country] ?: ErrorCode.GAME_COUNTRY_NOT_FOUND.raise("country" to country)

    private fun requireCountryOwnedByCurrentPlayer(
        currentState: GameState,
        country: String,
        countryState: CountryState,
    ) {
        if (countryState.ownerId != currentState.currentPlayerId) {
            ErrorCode.GAME_COUNTRY_NOT_OWNED.raise(
                "playerId" to currentState.currentPlayerId,
                "country" to country,
            )
        }
    }

    private fun requireDifferentCountries(
        sourceCountry: String,
        targetCountry: String,
    ) {
        if (sourceCountry == targetCountry) {
            ErrorCode.GAME_SAME_COUNTRY.raise()
        }
    }

    private fun requireConnectedCountries(
        mapConfig: MapConfig,
        sourceCountry: String,
        targetCountry: String,
    ) {
        if (!MapLogic.areAdjacent(mapConfig, sourceCountry, targetCountry)) {
            ErrorCode.GAME_COUNTRIES_NOT_CONNECTED.raise(
                "sourceCountry" to sourceCountry,
                "targetCountry" to targetCountry,
            )
        }
    }

    private fun requireFortifyAvailable(currentState: GameState) {
        if (currentState.playerFortified) {
            ErrorCode.GAME_FORTIFY_ALREADY_USED.raise()
        }
    }

    private fun nextPlayerTurn(
        playerIds: List<String>,
        currentPlayerId: String,
        map: Map<String, CountryState>,
    ): Pair<String, Boolean> {
        val activePlayerIds = playerIds.filter { playerId ->
            map.values.any { it.ownerId == playerId }
        }
        if (activePlayerIds.isEmpty()) {
            ErrorCode.GAME_NO_ACTIVE_PLAYERS.raise()
        }
        val currentPlayerIndex = playerIds.indexOf(currentPlayerId)
        if (currentPlayerIndex < 0) {
            ErrorCode.GAME_CURRENT_PLAYER_NOT_FOUND.raise("playerId" to currentPlayerId)
        }

        for (offset in 1..playerIds.size) {
            val nextPlayerIndex = (currentPlayerIndex + offset) % playerIds.size
            val nextPlayerId = playerIds[nextPlayerIndex]
            if (nextPlayerId in activePlayerIds) {
                return nextPlayerId to (nextPlayerIndex <= currentPlayerIndex)
            }
        }

        ErrorCode.GAME_NO_ACTIVE_PLAYERS.raise()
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

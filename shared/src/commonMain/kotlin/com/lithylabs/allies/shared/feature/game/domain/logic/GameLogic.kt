package com.lithylabs.allies.shared.feature.game.domain.logic

import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.service.*
import kotlin.random.*

object GameLogic {
    val DEFAULT_PLAYER_IDS: List<Int> = (0..5).toList()
    const val MIN_PLAYERS = 2
    const val MAX_PLAYERS = 6
    const val DEFAULT_RESOURCE_GAIN = 3
    const val FORCED_CARD_TRADE_HAND_SIZE = 5
    private val playerColorPaletteIndexes = (0 until MAX_PLAYERS).toList()
    private val cardSymbols = listOf(
        RiskCardSymbol.Infantry,
        RiskCardSymbol.Cavalry,
        RiskCardSymbol.Artillery,
    )
    fun initializeBoard(
        mapConfig: MapConfig,
        playerIds: List<Int> = DEFAULT_PLAYER_IDS,
        playerControllers: Map<Int, PlayerController> = playerIds.associateWith { PlayerController.Human },
        initialTroopsPerPlayer: Int = initialTroopsPerPlayer(playerIds.size),
        random: Random = Random.Default,
    ): GameState {
        require(playerIds.size >= MIN_PLAYERS) { "At least $MIN_PLAYERS players are required." }
        require(playerIds.size <= MAX_PLAYERS) {
            "No more than $MAX_PLAYERS players are supported, but received ${playerIds.size} players."
        }

        val countryIds = mapConfig.countries.map { it.id }
        val shuffledCountryIds = countryIds.shuffled(random)
        val countries = linkedMapOf<String, CountryState>()
        val ownedCountryIdsByPlayer = playerIds.associateWith { mutableListOf<String>() }
        val players = playerIds
            .zip(playerColorPaletteIndexes.shuffled(random))
            .associate { (playerId, colorPaletteIndex) ->
                playerId to PlayerState(
                    id = playerId,
                    colorPaletteIndex = colorPaletteIndex,
                    controller = playerControllers[playerId] ?: PlayerController.Human,
                )
            }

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
            playerOrder = playerIds,
            map = countries,
            turnIndex = 0,
            roundNumber = 1,
            currentPlayerId = firstPlayerId,
            phase = TurnPhase.Draft,
            resources = resourceGain,
            resourceGain = resourceGain,
            cardDeck = buildRiskCardDeck(countryIds).shuffled(random),
            cardHands = playerIds.associateWith { emptyList() },
        )
    }

    fun initialActions(gameState: GameState): List<GameAction> = listOf(
        GameAction.StartTurn(
            actionIndex = 0,
            playerId = gameState.currentPlayerId,
            roundNumber = gameState.roundNumber,
            resources = gameState.resources,
        ),
    )

    fun projectActions(
        initialGameState: GameState,
        actions: List<GameAction>,
    ): GameState {
        var gameState = initialGameState
        val previousActions = mutableListOf<GameAction>()
        actions.forEach { action ->
            gameState = applyActionResult(gameState, action, previousActions)
            gameState = applyActionSideEffect(gameState, action)
            previousActions += action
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
        val eliminatedPlayerCardTransfer = (resolvedAction as? GameAction.AttackCountry)
            ?.let { attack -> eliminatedPlayerCardTransfer(gameState, currentState, attack) }
        val sideEffects = buildList {
            if (eliminatedPlayerCardTransfer != null) {
                add(eliminatedPlayerCardTransfer.toAction(resolvedAction.actionIndex + size + 1))
                if (eliminatedPlayerCardTransfer.shouldResumeDraft) {
                    add(GameAction.ResumeDraft(resolvedAction.actionIndex + size + 1))
                }
            }
        }
        val actions = listOf(resolvedAction) + sideEffects
        validateActionIndices(actionHistory, actions)
        val projectedState = actions.fold(gameState) { updatedState, actionToApply ->
            applyActionResult(updatedState, actionToApply, actionHistory + actions.takeWhile { it != actionToApply })
        }
        val updatedState = when (resolvedAction) {
            is GameAction.TradeCards -> applyTradeToCardState(projectedState, currentState.playerId, resolvedAction)
            is GameAction.AttackCountry -> applyEliminatedPlayerCardTransfer(projectedState, eliminatedPlayerCardTransfer)
            else -> projectedState
        }
        return AppliedGameSteps(
            steps = buildAppliedSteps(
                initialGameState = gameState,
                actions = actions.dropLast(1),
                finalAction = actions.last(),
                finalGameState = updatedState,
            )
        )
    }

    fun endDraft(gameState: GameState): GameState {
        val actionIndex = nextActionIndex()
        return applyAction(gameState, mapConfig = emptyMapConfig(), action = GameAction.EndDraft(actionIndex))
    }

    fun currentDraftTroopsByCountry(
        actions: List<GameAction>,
        currentState: GameState,
    ): Map<String, Int> {
        if (currentState.phase != TurnPhase.Draft) {
            return emptyMap()
        }

        val draftStartIndex = actions.indexOfLast { action ->
            when (action) {
                is GameAction.StartTurn -> action.playerId == currentState.playerId
                is GameAction.ResumeDraft -> true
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

    fun currentDraftTroopsByCountry(
        actions: List<GameAction>,
        currentState: GameView,
    ): Map<String, Int> {
        if (currentState.phase != TurnPhase.Draft) {
            return emptyMap()
        }

        val draftStartIndex = actions.indexOfLast { action ->
            when (action) {
                is GameAction.StartTurn -> action.playerId == currentState.playerId
                is GameAction.ResumeDraft -> true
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
        actions.sinceLastStartTurn().forEach { action ->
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
        val actionIndex = nextActionIndex()
        return applyAction(gameState, mapConfig = emptyMapConfig(), action = GameAction.EndAttack(actionIndex))
    }

    fun endTurn(
        gameState: GameState,
        mapConfig: MapConfig = emptyMapConfig(),
        random: Random = Random.Default,
        actionHistory: List<GameAction> = emptyList(),
    ): GameState = endTurnWithActions(
        gameState = gameState,
        mapConfig = mapConfig,
        random = random,
        actionHistory = actionHistory,
    ).gameState

    fun endTurnWithActions(
        gameState: GameState,
        mapConfig: MapConfig = emptyMapConfig(),
        random: Random = Random.Default,
        actionHistory: List<GameAction> = emptyList(),
    ): AppliedGameSteps {
        val currentState = projectCurrentState(gameState)
        require(currentState.phase == TurnPhase.Fortify) { "Can only end turn during the fortify phase." }

        val endTurnAction = GameAction.EndTurn(nextActionIndex(actionHistory))
        val conqueredThisTurn = actionHistory
            .sinceLastStartTurn()
            .any { it is GameAction.AttackCountry && it.conquered }
        val cardAward = if (conqueredThisTurn) {
            drawCardForPlayer(gameState, currentState.playerId, random)
        } else {
            null
        }
        val endActions = listOfNotNull(
            endTurnAction,
            cardAward?.let {
                GameAction.AwardCard(
                    actionIndex = endTurnAction.actionIndex + 1,
                    awardedPlayerId = currentState.playerId,
                    cardId = it.card.id,
                )
            },
        )
        validateActionIndices(actionHistory, endActions)
        val completedState = endActions.fold(gameState) { updatedState, actionToApply ->
            applyActionResult(updatedState, actionToApply, actionHistory + endActions.takeWhile { it != actionToApply })
        }
        val cardAwardedState = cardAward?.gameState ?: gameState
        val completedMap = completedState.map
        val (nextPlayerId, startsNextRound) = nextPlayerTurn(gameState.playerOrder, currentState.playerId, completedMap)
        val nextRoundNumber = if (startsNextRound) {
            currentState.roundNumber + 1
        } else {
            currentState.roundNumber
        }
        val resourceGain = calculateResourceGain(mapConfig, completedMap, nextPlayerId)
        val startTurnAction = GameAction.StartTurn(
            actionIndex = endTurnAction.actionIndex + endActions.size,
            playerId = nextPlayerId,
            roundNumber = nextRoundNumber,
            resources = resourceGain,
        )
        val allActions = endActions + startTurnAction
        validateActionIndices(actionHistory, allActions)
        val nextStateBase = cardAwardedState.copy(
            map = completedMap,
            turnIndex = currentState.turnIndex + 1,
            roundNumber = nextRoundNumber,
            currentPlayerId = nextPlayerId,
            phase = TurnPhase.Draft,
            resources = resourceGain,
            resourceGain = resourceGain,
        )
        return AppliedGameSteps(
            steps = buildAppliedSteps(
                initialGameState = gameState,
                actions = allActions.dropLast(1),
                finalAction = allActions.last(),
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
            players = if (update.players.isEmpty()) gameState.players else gameState.players + update.players,
            playerOrder = update.playerOrder.ifEmpty { gameState.playerOrder },
            map = update.map ?: gameState.map,
            turnIndex = update.turnIndex ?: gameState.turnIndex,
            roundNumber = update.roundNumber ?: gameState.roundNumber,
            currentPlayerId = update.currentPlayerId ?: gameState.currentPlayerId,
            phase = update.phase ?: gameState.phase,
            resources = update.resources ?: gameState.resources,
            resourceGain = update.resourceGain ?: gameState.resourceGain,
            cardDeck = update.cardDeck ?: gameState.cardDeck,
            cardDiscards = update.cardDiscards ?: gameState.cardDiscards,
            cardHands = if (update.cardHands.isEmpty()) gameState.cardHands else gameState.cardHands + update.cardHands,
            nextCardTradeBonus = update.nextCardTradeBonus ?: gameState.nextCardTradeBonus,
        )
    }

    fun currentPlayerCards(gameState: GameState): List<RiskCard> {
        val currentState = projectCurrentState(gameState)
        return gameState.cardHands[currentState.playerId].orEmpty()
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
        playerId: Int,
    ): Int = maxOf(DEFAULT_RESOURCE_GAIN, countries.values.count { it.ownerId == playerId } / 3)

    fun calculateResourceGain(
        mapConfig: MapConfig,
        countries: Map<String, CountryState>,
        playerId: Int,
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

        is GameAction.StartTurn -> action

        is GameAction.AdjustDraftTroops -> {
            require(currentState.phase == TurnPhase.Draft) { "Troops can only be adjusted during the draft phase." }
            require(action.numberTroops != 0) { "Must adjust at least one troop." }
            val countryState = currentState.map.getValue(action.country)
            require(countryState.ownerId == currentState.playerId) { "Player ${currentState.playerId} does not own ${action.country}." }
            if (action.numberTroops > 0) {
                require(currentState.resources >= action.numberTroops) { "Not enough resources remain." }
            } else {
                val draftedTroops = currentDraftTroopsByCountry(actionHistory, currentState)[action.country] ?: 0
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
            AttackResolver.resolve(
                actionIndex = action.actionIndex,
                attackerCountry = action.attackerCountry,
                defenderCountry = action.defenderCountry,
                attackerTroops = attackerState.troopCount,
                defenderTroops = defenderState.troopCount,
                random = random,
            )
        }

        is GameAction.MoveConqueredTroops -> {
            require(currentState.phase == TurnPhase.Attack) { "Conquered troops can only be moved during the attack phase." }
            val attack = actionHistory.getOrNull(action.attackActionIndex)
            require(attack is GameAction.AttackCountry) { "Action ${action.attackActionIndex} is not an attack." }
            require(attack.conquered) { "Action ${action.attackActionIndex} did not conquer a country." }
            val movableTroops = attack.attackerTroops - attack.attackerLosses
            require(action.remainingTroops >= 1) { "Attacking country must keep at least one troop." }
            require(action.movedTroops >= 1) { "Conquered country must receive at least one troop." }
            require(action.remainingTroops + action.movedTroops == movableTroops) {
                "Moved and remaining troops must equal $movableTroops."
            }
            action
        }

        is GameAction.PlayerEliminated -> action

        is GameAction.ResumeDraft -> {
            require(currentState.phase == TurnPhase.Attack) { "Can only resume draft during the attack phase." }
            action
        }

        is GameAction.AwardCard -> action

        is GameAction.TargetFortifyCountry -> {
            require(currentState.phase == TurnPhase.Fortify) { "Countries can only be targeted for fortify during the fortify phase." }
            require(!actionHistory.sinceLastStartTurn().any { it is GameAction.FortifyCountry }) { "Can only fortify once per turn." }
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
            require(!actionHistory.sinceLastStartTurn().any { it is GameAction.FortifyCountry }) { "Can only fortify once per turn." }
            require(pendingFortifyTarget(actionHistory) == action.sourceCountry to action.targetCountry) {
                "Fortify must match the targeted fortify countries."
            }
            val sourceState = requireCanFortify(currentState, mapConfig, action.sourceCountry, action.targetCountry)
            require(sourceState.troopCount > action.numberTroops) { "Source country must keep at least one troop." }
            action
        }

        is GameAction.TradeCards -> {
            require(currentState.phase == TurnPhase.Draft) { "Cards can only be traded during the draft phase." }
            val hand = gameState.cardHands[currentState.playerId].orEmpty()
            val tradedCards = action.cardIds.map { cardId ->
                hand.firstOrNull { it.id == cardId } ?: throw IllegalArgumentException("Player ${currentState.playerId} does not hold card $cardId.")
            }
            require(action.cardIds.distinct().size == action.cardIds.size) { "Cannot trade the same card more than once." }
            require(isValidTradeSet(tradedCards)) { "Cards do not form a valid trade set." }
            action.copy(troopBonus = gameState.nextCardTradeBonus)
        }

        is GameAction.EndDraft -> {
            require(currentState.phase == TurnPhase.Draft) { "Can only end draft during the draft phase." }
            require(currentState.resources == 0) { "Cannot end draft while resources remain." }
            require(gameState.cardHands[currentState.playerId].orEmpty().size < FORCED_CARD_TRADE_HAND_SIZE) {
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
        previousActions: List<GameAction> = emptyList(),
    ): GameState = when (action) {
        is GameAction.StartGame -> gameState

        is GameAction.StartTurn -> gameState.copy(
            turnIndex = previousActions.count { it is GameAction.StartTurn },
            currentPlayerId = action.playerId,
            roundNumber = action.roundNumber,
            phase = TurnPhase.Draft,
            resources = action.resources,
            resourceGain = action.resources,
        )

        is GameAction.AdjustDraftTroops -> gameState.copy(
            map = gameState.map.updatedCountry(action.country) {
                it.copy(troopCount = it.troopCount + action.numberTroops)
            },
            resources = gameState.resources - action.numberTroops,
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
        )

        is GameAction.MoveConqueredTroops -> {
            val attack = previousActions.getOrNull(action.attackActionIndex) as? GameAction.AttackCountry
                ?: return gameState
            gameState.copy(
                map = gameState.map
                    .updatedCountry(attack.attackerCountry) {
                        it.copy(troopCount = action.remainingTroops)
                    }
                    .updatedCountry(attack.defenderCountry) {
                        it.copy(troopCount = action.movedTroops)
                    },
            )
        }

        is GameAction.PlayerEliminated -> gameState

        is GameAction.ResumeDraft -> gameState.copy(phase = TurnPhase.Draft)

        is GameAction.AwardCard -> gameState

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
        )

        is GameAction.TradeCards -> gameState.copy(
            resources = gameState.resources + action.troopBonus,
        )

        is GameAction.EndDraft -> gameState.copy(phase = TurnPhase.Attack)

        is GameAction.EndAttack -> gameState.copy(phase = TurnPhase.Fortify)

        is GameAction.EndTurn -> gameState
    }

    private fun applyActionSideEffect(
        gameState: GameState,
        action: GameAction,
    ): GameState = when (action) {
        is GameAction.TradeCards -> applyTradeToCardState(gameState, gameState.currentPlayerId, action)
        is GameAction.PlayerEliminated -> applyPlayerEliminatedAction(gameState, action)
        is GameAction.AwardCard -> applyAwardCardAction(gameState, action)
        else -> gameState
    }

    private fun validateActionIndices(
        actionHistory: List<GameAction>,
        actions: List<GameAction>,
    ) {
        if (actionHistory.isEmpty()) return

        actions.forEachIndexed { offset, action ->
            val expectedActionIndex = actionHistory.size + offset
            require(action.actionIndex == expectedActionIndex) {
                "Expected action index $expectedActionIndex, but received ${action.actionIndex}."
            }
        }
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
        playerId: Int,
        action: GameAction.TradeCards,
    ): GameState {
        val tradedCardIds = action.cardIds.toSet()
        val hand = gameState.cardHands[playerId].orEmpty()
        val tradedCards = hand.filter { it.id in tradedCardIds }
        return gameState.copy(
            cardHands = gameState.cardHands + (playerId to hand.filterNot { it.id in tradedCardIds }),
            cardDiscards = gameState.cardDiscards + tradedCards,
            nextCardTradeBonus = nextTradeBonusAfter(action.troopBonus),
        )
    }

    private data class EliminatedPlayerCardTransfer(
        val attackerPlayerId: Int,
        val defenderPlayerId: Int,
        val transferredCardIds: List<String>,
        val shouldResumeDraft: Boolean,
    ) {
        fun toAction(actionIndex: Int): GameAction.PlayerEliminated = GameAction.PlayerEliminated(
            actionIndex = actionIndex,
            eliminatedPlayerId = defenderPlayerId,
            eliminatedByPlayerId = attackerPlayerId,
            transferredCardIds = transferredCardIds,
        )
    }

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
                resources = currentState.resources,
            ),
            action = action,
        )
        if (projectedState.map.values.any { it.ownerId == defenderPlayerId }) {
            return null
        }

        val attackerCards = gameState.cardHands[attackerPlayerId].orEmpty()
        val defenderCards = gameState.cardHands[defenderPlayerId].orEmpty()
        if (defenderCards.isEmpty()) {
            return null
        }

        return EliminatedPlayerCardTransfer(
            attackerPlayerId = attackerPlayerId,
            defenderPlayerId = defenderPlayerId,
            transferredCardIds = defenderCards.map { it.id },
            shouldResumeDraft = attackerCards.size + defenderCards.size > FORCED_CARD_TRADE_HAND_SIZE,
        )
    }

    private fun applyEliminatedPlayerCardTransfer(
        gameState: GameState,
        transfer: EliminatedPlayerCardTransfer?,
    ): GameState {
        if (transfer == null) return gameState

        val attackerCards = gameState.cardHands[transfer.attackerPlayerId].orEmpty()
        val defenderCards = gameState.cardHands[transfer.defenderPlayerId].orEmpty()
        return gameState.copy(
            cardHands = gameState.cardHands +
                (transfer.attackerPlayerId to (attackerCards + defenderCards)) +
                (transfer.defenderPlayerId to emptyList()),
        )
    }

    private fun applyPlayerEliminatedAction(
        gameState: GameState,
        action: GameAction.PlayerEliminated,
    ): GameState {
        val transferredCardIds = action.transferredCardIds.toSet()
        val attackerCards = gameState.cardHands[action.eliminatedByPlayerId].orEmpty()
        val defenderCards = gameState.cardHands[action.eliminatedPlayerId].orEmpty()
        val transferredCards = defenderCards.filter { it.id in transferredCardIds }
        return gameState.copy(
            cardHands = gameState.cardHands +
                (action.eliminatedByPlayerId to (attackerCards + transferredCards)) +
                (action.eliminatedPlayerId to defenderCards.filterNot { it.id in transferredCardIds }),
        )
    }

    private fun applyAwardCardAction(
        gameState: GameState,
        action: GameAction.AwardCard,
    ): GameState {
        val card = gameState.cardDeck.firstOrNull { it.id == action.cardId }
            ?: gameState.cardDiscards.firstOrNull { it.id == action.cardId }
            ?: return gameState
        val awardedHand = gameState.cardHands[action.awardedPlayerId].orEmpty() + card
        return gameState.copy(
            cardDeck = gameState.cardDeck.filterNot { it.id == action.cardId },
            cardDiscards = gameState.cardDiscards.filterNot { it.id == action.cardId },
            cardHands = gameState.cardHands + (action.awardedPlayerId to awardedHand),
        )
    }

    private data class CardAward(
        val gameState: GameState,
        val card: RiskCard,
    )

    private fun drawCardForPlayer(
        gameState: GameState,
        playerId: Int,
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
                cardHands = gameState.cardHands + (playerId to (gameState.cardHands[playerId].orEmpty() + drawnCard)),
            ),
            card = drawnCard,
        )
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
        require(sourceState.ownerId == currentState.playerId) { "Player ${currentState.playerId} does not own $sourceCountry." }
        require(targetState.ownerId != currentState.playerId) { "Player ${currentState.playerId} already owns $targetCountry." }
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
        require(sourceState.ownerId == currentState.playerId) { "Player ${currentState.playerId} does not own $sourceCountry." }
        require(targetState.ownerId == currentState.playerId) { "Player ${currentState.playerId} does not own $targetCountry." }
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
        playerOrder: List<Int>,
        currentPlayerId: Int,
        map: Map<String, CountryState>,
    ): Pair<Int, Boolean> {
        val activePlayerIds = playerOrder.filter { playerId ->
            map.values.any { it.ownerId == playerId }
        }
        require(activePlayerIds.isNotEmpty()) { "No active players remain." }
        val currentPlayerIndex = playerOrder.indexOf(currentPlayerId)
        require(currentPlayerIndex >= 0) { "Current player is not in player order." }

        for (offset in 1..playerOrder.size) {
            val nextPlayerIndex = (currentPlayerIndex + offset) % playerOrder.size
            val nextPlayerId = playerOrder[nextPlayerIndex]
            if (nextPlayerId in activePlayerIds) {
                return nextPlayerId to (nextPlayerIndex <= currentPlayerIndex)
            }
        }

        error("No active players found in player order.")
    }

    private fun List<GameAction>.sinceLastStartTurn(): List<GameAction> =
        drop(indexOfLast { it is GameAction.StartTurn }.coerceAtLeast(0))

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
}

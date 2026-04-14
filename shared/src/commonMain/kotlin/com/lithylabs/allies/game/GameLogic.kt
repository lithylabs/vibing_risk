package com.lithylabs.allies.game

import kotlin.random.*

object GameLogic {
    val DEFAULT_PLAYER_IDS: List<Int> = (0..5).toList()
    const val MIN_PLAYERS = 2
    const val MAX_PLAYERS = 6
    const val DEFAULT_RESOURCE_GAIN = 3
    const val FORCED_CARD_TRADE_HAND_SIZE = 5
    private val cardSymbols = listOf(
        RiskCardSymbol.Infantry,
        RiskCardSymbol.Cavalry,
        RiskCardSymbol.Artillery,
    )
    private val playerColorPalette = listOf(
        0xFFE53935.toInt(),
        0xFF1E88E5.toInt(),
        0xFF43A047.toInt(),
        0xFFFDD835.toInt(),
        0xFF8E24AA.toInt(),
        0xFFFB8C00.toInt(),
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
            .zip(playerColorPalette.shuffled(random))
            .associate { (playerId, colorArgb) ->
                playerId to PlayerState(
                    id = playerId,
                    colorArgb = colorArgb,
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
            initialMap = countries,
            turns = listOf(
                PlayerTurn(
                    turnIndex = 0,
                    roundNumber = 1,
                    playerId = firstPlayerId,
                    startingMap = countries,
                    startingResources = resourceGain,
                    resourceGain = resourceGain,
                    actions = listOf(
                        GameAction.InitializeGame(
                            actionIndex = 0,
                            playerIds = playerIds,
                            initialMap = countries,
                        ),
                        GameAction.StartTurn(
                            actionIndex = 1,
                            playerId = firstPlayerId,
                            roundNumber = 1,
                            resources = resourceGain,
                        ),
                    ),
                )
            ),
            cardDeck = buildRiskCardDeck(countryIds).shuffled(random),
            cardHands = playerIds.associateWith { emptyList() },
        )
    }

    fun initialTroopsPerPlayer(playerCount: Int): Int = when (playerCount) {
        2 -> 40
        3 -> 35
        4 -> 30
        5 -> 25
        6 -> 20
        else -> throw IllegalArgumentException("No starting troop count is defined for $playerCount players.")
    }

    fun projectCurrentState(gameState: GameState): CurrentState {
        val currentTurn = gameState.turns.lastOrNull()
        if (currentTurn == null) {
            val firstPlayerId = gameState.playerOrder.first()
            val resourceGain = calculateResourceGain(gameState.initialMap, firstPlayerId)
            return CurrentState(
                turnIndex = 0,
                roundNumber = 1,
                playerId = firstPlayerId,
                phase = TurnPhase.Draft,
                map = gameState.initialMap,
                resources = resourceGain,
                resourceGain = resourceGain,
            )
        }

        return replayTurn(currentTurn)
    }

    fun replayTurn(playerTurn: PlayerTurn): CurrentState {
        var currentState = CurrentState(
            turnIndex = playerTurn.turnIndex,
            roundNumber = playerTurn.roundNumber,
            playerId = playerTurn.playerId,
            phase = TurnPhase.Draft,
            map = playerTurn.startingMap,
            resources = playerTurn.startingResources,
            resourceGain = playerTurn.resourceGain,
        )
        val previousActions = mutableListOf<GameAction>()
        playerTurn.actions.forEach { action ->
            currentState = applyActionResult(currentState, action, previousActions)
            previousActions += action
        }
        return currentState
    }

    fun applyAction(
        gameState: GameState,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random = Random.Default,
    ): GameState {
        val currentTurn = gameState.currentTurn()
        val currentState = projectCurrentState(gameState)
        val resolvedAction = resolveAction(gameState, currentTurn, currentState, mapConfig, action, random)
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
        val updatedState = appendActions(gameState, listOf(resolvedAction) + sideEffects)
        return when (resolvedAction) {
            is GameAction.TradeCards -> applyTradeToCardState(updatedState, currentState.playerId, resolvedAction)
            is GameAction.AttackCountry -> applyEliminatedPlayerCardTransfer(updatedState, eliminatedPlayerCardTransfer)
            else -> updatedState
        }
    }

    fun endDraft(gameState: GameState): GameState {
        val actionIndex = nextActionIndex(gameState.currentTurn())
        return applyAction(gameState, mapConfig = emptyMapConfig(), action = GameAction.EndDraft(actionIndex))
    }

    fun endAttack(gameState: GameState): GameState {
        val actionIndex = nextActionIndex(gameState.currentTurn())
        return applyAction(gameState, mapConfig = emptyMapConfig(), action = GameAction.EndAttack(actionIndex))
    }

    fun endTurn(
        gameState: GameState,
        mapConfig: MapConfig = emptyMapConfig(),
        random: Random = Random.Default,
    ): GameState {
        val currentTurn = gameState.currentTurn()
        val currentState = projectCurrentState(gameState)
        require(currentState.phase == TurnPhase.Fortify) { "Can only end turn during the fortify phase." }

        val endTurnAction = GameAction.EndTurn(nextActionIndex(currentTurn))
        val cardAward = if (currentTurn.actions.any { it is GameAction.AttackCountry && it.conquered }) {
            drawCardForPlayer(gameState, currentTurn.playerId, random)
        } else {
            null
        }
        val completedTurn = currentTurn.copy(
            actions = currentTurn.actions + listOfNotNull(
                endTurnAction,
                cardAward?.let {
                    GameAction.AwardCard(
                        actionIndex = endTurnAction.actionIndex + 1,
                        playerId = currentTurn.playerId,
                        cardId = it.card.id,
                    )
                },
            ),
            completed = true,
        )
        val completedCurrentState = replayTurn(completedTurn)
        val cardAwardedState = cardAward?.gameState ?: gameState
        val (nextPlayerId, startsNextRound) = nextPlayerTurn(gameState.playerOrder, currentTurn.playerId, completedCurrentState.map)
        val nextRoundNumber = if (startsNextRound) {
            currentTurn.roundNumber + 1
        } else {
            currentTurn.roundNumber
        }
        val resourceGain = calculateResourceGain(mapConfig, completedCurrentState.map, nextPlayerId)
        val nextTurn = PlayerTurn(
            turnIndex = currentTurn.turnIndex + 1,
            roundNumber = nextRoundNumber,
            playerId = nextPlayerId,
            startingMap = completedCurrentState.map,
            startingResources = resourceGain,
            resourceGain = resourceGain,
            actions = listOf(
                GameAction.StartTurn(
                    actionIndex = 0,
                    playerId = nextPlayerId,
                    roundNumber = nextRoundNumber,
                    resources = resourceGain,
                )
            ),
        )

        return cardAwardedState.copy(
            turns = cardAwardedState.turns.dropLast(1) + completedTurn + nextTurn,
        )
    }

    fun incorporateUpdate(
        gameState: GameState,
        update: GameStateUpdate,
    ): GameState {
        val turnsByIndex = gameState.turns.associateBy { it.turnIndex }.toMutableMap()
        update.turns.forEach { turn ->
            turnsByIndex[turn.turnIndex] = turn
        }

        return gameState.copy(
            players = if (update.players.isEmpty()) gameState.players else gameState.players + update.players,
            playerOrder = update.playerOrder.ifEmpty { gameState.playerOrder },
            initialMap = update.initialMap ?: gameState.initialMap,
            turns = turnsByIndex.values.sortedBy { it.turnIndex },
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

    fun nextActionIndex(gameState: GameState): Int = nextActionIndex(gameState.currentTurn())

    private fun resolveAction(
        gameState: GameState,
        currentTurn: PlayerTurn,
        currentState: CurrentState,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random,
    ): GameAction = when (action) {
        is GameAction.InitializeGame -> action

        is GameAction.StartTurn -> action

        is GameAction.AdjustDraftTroops -> {
            require(currentState.phase == TurnPhase.Draft) { "Troops can only be adjusted during the draft phase." }
            require(action.numberTroops > 0) { "Must place at least one troop." }
            require(currentState.resources >= action.numberTroops) { "Not enough resources remain." }
            val countryState = currentState.map.getValue(action.country)
            require(countryState.ownerId == currentState.playerId) { "Player ${currentState.playerId} does not own ${action.country}." }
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
            val attack = currentTurn.actions.getOrNull(action.attackActionIndex)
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

        is GameAction.FortifyCountry -> {
            require(currentState.phase == TurnPhase.Fortify) { "Countries can only be fortified during the fortify phase." }
            require(action.numberTroops > 0) { "Must fortify with at least one troop." }
            require(!currentTurn.actions.any { it is GameAction.FortifyCountry }) { "Can only fortify once per turn." }
            val sourceState = currentState.map.getValue(action.sourceCountry)
            val targetState = currentState.map.getValue(action.targetCountry)
            require(sourceState.ownerId == currentState.playerId) { "Player ${currentState.playerId} does not own ${action.sourceCountry}." }
            require(targetState.ownerId == currentState.playerId) { "Player ${currentState.playerId} does not own ${action.targetCountry}." }
            require(action.sourceCountry != action.targetCountry) { "Source and target countries must differ." }
            val connectedOwnedCountryIds = MapLogic.connectedOwnedCountryIds(
                mapConfig = mapConfig,
                countries = currentState.map,
                sourceCountry = action.sourceCountry,
            )
            require(action.targetCountry in connectedOwnedCountryIds) {
                "${action.sourceCountry} is not connected to ${action.targetCountry}."
            }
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
        currentState: CurrentState,
        action: GameAction,
        previousActions: List<GameAction> = emptyList(),
    ): CurrentState = when (action) {
        is GameAction.InitializeGame -> currentState

        is GameAction.StartTurn -> currentState

        is GameAction.AdjustDraftTroops -> currentState.copy(
            map = currentState.map.updatedCountry(action.country) {
                it.copy(troopCount = it.troopCount + action.numberTroops)
            },
            resources = currentState.resources - action.numberTroops,
        )

        is GameAction.TargetCountry -> currentState

        is GameAction.AttackCountry -> currentState.copy(
            map = currentState.map
                .updatedCountry(action.attackerCountry) {
                    it.copy(troopCount = action.attackerTroops - action.attackerLosses - action.movedTroops)
                }
                .updatedCountry(action.defenderCountry) {
                    if (action.conquered) {
                        it.copy(
                            ownerId = currentState.map.getValue(action.attackerCountry).ownerId,
                            troopCount = action.movedTroops,
                        )
                    } else {
                        it.copy(troopCount = action.defenderTroops - action.defenderLosses)
                    }
                },
        )

        is GameAction.MoveConqueredTroops -> {
            val attack = previousActions.getOrNull(action.attackActionIndex) as? GameAction.AttackCountry
                ?: return currentState
            currentState.copy(
                map = currentState.map
                    .updatedCountry(attack.attackerCountry) {
                        it.copy(troopCount = action.remainingTroops)
                    }
                    .updatedCountry(attack.defenderCountry) {
                        it.copy(troopCount = action.movedTroops)
                    },
            )
        }

        is GameAction.PlayerEliminated -> currentState

        is GameAction.ResumeDraft -> currentState.copy(phase = TurnPhase.Draft)

        is GameAction.AwardCard -> currentState

        is GameAction.FortifyCountry -> currentState.copy(
            map = currentState.map
                .updatedCountry(action.sourceCountry) {
                    it.copy(troopCount = it.troopCount - action.numberTroops)
                }
                .updatedCountry(action.targetCountry) {
                    it.copy(troopCount = it.troopCount + action.numberTroops)
                },
        )

        is GameAction.TradeCards -> currentState.copy(
            resources = currentState.resources + action.troopBonus,
        )

        is GameAction.EndDraft -> currentState.copy(phase = TurnPhase.Attack)

        is GameAction.EndAttack -> currentState.copy(phase = TurnPhase.Fortify)

        is GameAction.EndTurn -> currentState
    }

    private fun appendActions(
        gameState: GameState,
        actions: List<GameAction>,
    ): GameState {
        val currentTurn = gameState.currentTurn()
        actions.forEachIndexed { offset, action ->
            val expectedActionIndex = nextActionIndex(currentTurn) + offset
            require(action.actionIndex == expectedActionIndex) {
                "Expected action index $expectedActionIndex, but received ${action.actionIndex}."
            }
        }
        return gameState.copy(
            turns = gameState.turns.dropLast(1) + currentTurn.copy(
                actions = currentTurn.actions + actions,
            ),
        )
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
            playerId = defenderPlayerId,
            eliminatedByPlayerId = attackerPlayerId,
            transferredCardIds = transferredCardIds,
        )
    }

    private fun eliminatedPlayerCardTransfer(
        gameState: GameState,
        currentState: CurrentState,
        action: GameAction.AttackCountry,
    ): EliminatedPlayerCardTransfer? {
        if (!action.conquered) return null

        val attackerPlayerId = currentState.map.getValue(action.attackerCountry).ownerId
        val defenderPlayerId = currentState.map.getValue(action.defenderCountry).ownerId
        val projectedState = applyActionResult(currentState, action)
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
        currentState: CurrentState,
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

    private fun GameState.currentTurn(): PlayerTurn {
        val currentTurn = turns.lastOrNull()
        require(currentTurn != null) { "Game has no active turn." }
        require(!currentTurn.completed) { "Game has no active incomplete turn." }
        return currentTurn
    }

    private fun nextActionIndex(playerTurn: PlayerTurn): Int = playerTurn.actions.size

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

package com.lithylabs.allies

import kotlin.random.*

object GameLogic {
    val DEFAULT_PLAYER_IDS: List<Int> = (0..5).toList()
    const val MIN_PLAYERS = 2
    const val MAX_PLAYERS = 6
    const val DEFAULT_INITIAL_TROOPS_PER_PLAYER = 16
    const val DEFAULT_RESOURCE_GAIN = 3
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
        initialTroopsPerPlayer: Int = DEFAULT_INITIAL_TROOPS_PER_PLAYER,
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
        val resourceGain = calculateResourceGain(countries, firstPlayerId)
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
                )
            ),
        )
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

    fun replayTurn(playerTurn: PlayerTurn): CurrentState =
        playerTurn.actions.fold(
            CurrentState(
                turnIndex = playerTurn.turnIndex,
                roundNumber = playerTurn.roundNumber,
                playerId = playerTurn.playerId,
                phase = TurnPhase.Draft,
                map = playerTurn.startingMap,
                resources = playerTurn.startingResources,
                resourceGain = playerTurn.resourceGain,
            )
        ) { currentState, action ->
            applyActionResult(currentState, action)
        }

    fun applyAction(
        gameState: GameState,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random = Random.Default,
    ): GameState {
        val currentTurn = gameState.currentTurn()
        val currentState = projectCurrentState(gameState)
        val resolvedAction = resolveAction(currentTurn, currentState, mapConfig, action, random)
        return appendAction(gameState, resolvedAction)
    }

    fun endDraft(gameState: GameState): GameState {
        val actionIndex = nextActionIndex(gameState.currentTurn())
        return applyAction(gameState, mapConfig = emptyMapConfig(), action = GameAction.EndDraft(actionIndex))
    }

    fun endAttack(gameState: GameState): GameState {
        val actionIndex = nextActionIndex(gameState.currentTurn())
        return applyAction(gameState, mapConfig = emptyMapConfig(), action = GameAction.EndAttack(actionIndex))
    }

    fun endTurn(gameState: GameState): GameState {
        val currentTurn = gameState.currentTurn()
        val currentState = projectCurrentState(gameState)
        require(currentState.phase == TurnPhase.Fortify) { "Can only end turn during the fortify phase." }

        val completedTurn = currentTurn.copy(
            actions = currentTurn.actions + GameAction.EndTurn(nextActionIndex(currentTurn)),
            completed = true,
        )
        val completedCurrentState = replayTurn(completedTurn)
        val (nextPlayerId, startsNextRound) = nextPlayerTurn(gameState.playerOrder, currentTurn.playerId, completedCurrentState.map)
        val nextRoundNumber = if (startsNextRound) {
            currentTurn.roundNumber + 1
        } else {
            currentTurn.roundNumber
        }
        val resourceGain = calculateResourceGain(completedCurrentState.map, nextPlayerId)
        val nextTurn = PlayerTurn(
            turnIndex = currentTurn.turnIndex + 1,
            roundNumber = nextRoundNumber,
            playerId = nextPlayerId,
            startingMap = completedCurrentState.map,
            startingResources = resourceGain,
            resourceGain = resourceGain,
        )

        return gameState.copy(
            turns = gameState.turns.dropLast(1) + completedTurn + nextTurn,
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
        )
    }

    fun updateConqueredMovedTroops(
        gameState: GameState,
        actionIndex: Int,
        movedTroops: Int,
    ): GameState {
        val currentTurn = gameState.currentTurn()
        val action = currentTurn.actions.getOrNull(actionIndex)
        require(action is GameAction.AttackCountry) { "Action $actionIndex is not an attack." }
        require(action.conquered) { "Action $actionIndex did not conquer a country." }

        val maxMovedTroops = action.attackerTroops - action.attackerLosses - 1
        require(maxMovedTroops >= 1) { "Conquered attack has no movable troops." }
        val updatedAction = action.copy(
            movedTroops = movedTroops.coerceIn(1, maxMovedTroops),
        )

        return gameState.copy(
            turns = gameState.turns.dropLast(1) + currentTurn.copy(
                actions = currentTurn.actions.map { existingAction ->
                    if (existingAction.actionIndex == actionIndex) updatedAction else existingAction
                },
            ),
        )
    }

    fun calculateResourceGain(
        countries: Map<String, CountryState>,
        playerId: Int,
    ): Int = maxOf(DEFAULT_RESOURCE_GAIN, countries.values.count { it.ownerId == playerId } / 3)

    fun nextActionIndex(gameState: GameState): Int = nextActionIndex(gameState.currentTurn())

    private fun resolveAction(
        currentTurn: PlayerTurn,
        currentState: CurrentState,
        mapConfig: MapConfig,
        action: GameAction,
        random: Random,
    ): GameAction = when (action) {
        is GameAction.PlaceTroops -> {
            require(currentState.phase == TurnPhase.Draft) { "Troops can only be placed during the draft phase." }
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

        is GameAction.EndDraft -> {
            require(currentState.phase == TurnPhase.Draft) { "Can only end draft during the draft phase." }
            require(currentState.resources == 0) { "Cannot end draft while resources remain." }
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
    ): CurrentState = when (action) {
        is GameAction.PlaceTroops -> currentState.copy(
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

        is GameAction.FortifyCountry -> currentState.copy(
            map = currentState.map
                .updatedCountry(action.sourceCountry) {
                    it.copy(troopCount = it.troopCount - action.numberTroops)
                }
                .updatedCountry(action.targetCountry) {
                    it.copy(troopCount = it.troopCount + action.numberTroops)
                },
        )

        is GameAction.EndDraft -> currentState.copy(phase = TurnPhase.Attack)

        is GameAction.EndAttack -> currentState.copy(phase = TurnPhase.Fortify)

        is GameAction.EndTurn -> currentState
    }

    private fun appendAction(
        gameState: GameState,
        action: GameAction,
    ): GameState {
        val currentTurn = gameState.currentTurn()
        require(action.actionIndex == nextActionIndex(currentTurn)) {
            "Expected action index ${nextActionIndex(currentTurn)}, but received ${action.actionIndex}."
        }
        return gameState.copy(
            turns = gameState.turns.dropLast(1) + currentTurn.copy(
                actions = currentTurn.actions + action,
            ),
        )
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

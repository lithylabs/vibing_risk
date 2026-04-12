package com.lithylabs.allies

import kotlin.random.*
import kotlin.test.*

class SharedCommonTest {

    @Test
    fun `initializeBoard assigns every country and reaches troop target per player`() {
        val mapConfig = MapConfig(
            width = 100.0,
            height = 100.0,
            countries = List(12) { index ->
                MapCountryConfig(
                    id = "country_$index",
                    name = "Country $index",
                    path = "",
                )
            },
        )

        val playerIds = listOf(0, 1, 2)
        val gameState = GameLogic.initializeBoard(
            mapConfig = mapConfig,
            playerIds = playerIds,
            initialTroopsPerPlayer = 16,
            random = Random(1234),
        )

        assertEquals(playerIds.toSet(), gameState.players.keys)
        assertEquals(playerIds.size, gameState.players.values.map { it.colorArgb }.distinct().size)
        assertEquals(playerIds, gameState.playerOrder)
        assertEquals(mapConfig.countries.size, gameState.initialMap.size)
        assertTrue(gameState.initialMap.keys.containsAll(mapConfig.countries.map { it.id }))
        playerIds.forEach { playerId ->
            val countries = gameState.initialMap.values.filter { it.ownerId == playerId }
            assertTrue(countries.isNotEmpty())
            assertEquals(16, countries.sumOf { it.troopCount })
        }

        val firstTurn = gameState.turns.single()
        assertEquals(0, firstTurn.turnIndex)
        assertEquals(1, firstTurn.roundNumber)
        assertEquals(playerIds.first(), firstTurn.playerId)
        assertEquals(gameState.initialMap, firstTurn.startingMap)
    }

    @Test
    fun `initializeBoard fails when player owns more countries than troop target`() {
        val mapConfig = MapConfig(
            width = 100.0,
            height = 100.0,
            countries = List(5) { index ->
                MapCountryConfig(
                    id = "country_$index",
                    name = "Country $index",
                    path = "",
                )
            },
        )

        val error = runCatching {
            GameLogic.initializeBoard(
                mapConfig = mapConfig,
                playerIds = listOf(0, 1),
                initialTroopsPerPlayer = 2,
                random = Random(1),
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `initializeBoard requires at least two players`() {
        val error = runCatching {
            GameLogic.initializeBoard(
                mapConfig = testMapConfig(),
                playerIds = listOf(0),
                random = Random(1),
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `initializeBoard supports no more than six players`() {
        val error = runCatching {
            GameLogic.initializeBoard(
                mapConfig = testMapConfig(),
                playerIds = (0..6).toList(),
                random = Random(1),
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `place troops records action and projected state spends draft resources`() {
        val gameState = testGameState()

        val updatedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.PlaceTroops(
                actionIndex = 0,
                country = "a",
                numberTroops = 1,
            ),
        )
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertEquals(4, currentState.map.getValue("a").troopCount)
        assertEquals(2, currentState.resources)
        assertEquals(1, updatedState.turns.single().actions.size)
        assertEquals(gameState.initialMap, updatedState.turns.single().startingMap)
    }

    @Test
    fun `turn advances draft attack fortify and next player`() {
        val draftedState = testGameState(startingResources = 0)

        val attackState = GameLogic.endDraft(draftedState)
        val fortifyState = GameLogic.endAttack(attackState)
        val nextPlayerState = GameLogic.endTurn(fortifyState)

        assertEquals(TurnPhase.Attack, GameLogic.projectCurrentState(attackState).phase)
        assertEquals(TurnPhase.Fortify, GameLogic.projectCurrentState(fortifyState).phase)
        assertTrue(nextPlayerState.turns.first().completed)

        val currentState = GameLogic.projectCurrentState(nextPlayerState)
        assertEquals(1, currentState.playerId)
        assertEquals(1, currentState.turnIndex)
        assertEquals(1, currentState.roundNumber)
        assertEquals(TurnPhase.Draft, currentState.phase)
        assertEquals(3, currentState.resources)
    }

    @Test
    fun `attack stores resolved result and projection captures target`() {
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        )

        val updatedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                sourceCountry = "a",
                targetCountry = "b",
                numberAttackTroops = 2,
            ),
        )
        val attackAction = updatedState.turns.single().actions.last() as GameAction.AttackCountry
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertTrue(attackAction.conquered)
        assertEquals(2, attackAction.movedTroops)
        assertEquals(0, attackAction.resultingOwnerId)
        assertEquals(0, currentState.map.getValue("b").ownerId)
        assertEquals(2, currentState.map.getValue("b").troopCount)
        assertEquals(1, currentState.map.getValue("a").troopCount)
    }

    @Test
    fun `incorporateUpdate replaces matching turn with longer server version`() {
        val gameState = testGameState()
        val serverTurn = gameState.turns.single().copy(
            actions = listOf(
                GameAction.PlaceTroops(
                    actionIndex = 0,
                    country = "a",
                    numberTroops = 1,
                )
            )
        )

        val updatedState = GameLogic.incorporateUpdate(
            gameState = gameState,
            update = GameStateUpdate(turns = listOf(serverTurn)),
        )

        assertEquals(serverTurn, updatedState.turns.single())
        assertEquals(4, GameLogic.projectCurrentState(updatedState).map.getValue("a").troopCount)
    }

    @Test
    fun `ui attack click targets before attacking`() {
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        )
        val currentState = GameLogic.projectCurrentState(gameState)
        val selectedSource = UiLogic.clickCountry(
            uiState = UiState(),
            currentState = currentState,
            mapConfig = testMapConfig(),
            country = "a",
            actionIndex = 1,
        )

        val targetResult = UiLogic.clickCountry(
            uiState = selectedSource.uiState,
            currentState = currentState,
            mapConfig = testMapConfig(),
            country = "b",
            actionIndex = 1,
        )
        val attackResult = UiLogic.clickCountry(
            uiState = targetResult.uiState,
            currentState = currentState,
            mapConfig = testMapConfig(),
            country = "b",
            actionIndex = 2,
        )

        assertEquals(GameAction.TargetCountry(1, "a", "b"), targetResult.action)
        assertEquals(GameAction.AttackCountry(2, "a", "b", 2), attackResult.action)
    }

    @Test
    fun `ui draft click places troop without selecting country`() {
        val currentState = GameLogic.projectCurrentState(testGameState())

        val result = UiLogic.clickCountry(
            uiState = UiState(),
            currentState = currentState,
            mapConfig = testMapConfig(),
            country = "a",
            actionIndex = 0,
        )

        assertEquals(UiState(), result.uiState)
        assertEquals(GameAction.PlaceTroops(0, "a", 1), result.action)
    }

    @Test
    fun `ui fortify creates fortify action after selecting two owned countries`() {
        val gameState = testGameState(
            countries = testCountries() + ("b" to CountryState(ownerId = 0, troopCount = 1)),
            actions = listOf(
                GameAction.EndDraft(actionIndex = 0),
                GameAction.EndAttack(actionIndex = 1),
            ),
            startingResources = 0,
        )
        val currentState = GameLogic.projectCurrentState(gameState)
        val selectedSource = UiLogic.clickCountry(
            uiState = UiState(),
            currentState = currentState,
            mapConfig = testMapConfig(),
            country = "a",
            actionIndex = 2,
        )

        val fortifyResult = UiLogic.clickCountry(
            uiState = selectedSource.uiState,
            currentState = currentState,
            mapConfig = testMapConfig(),
            country = "b",
            actionIndex = 2,
        )

        assertEquals(GameAction.FortifyCountry(2, "a", "b"), fortifyResult.action)
    }

    private fun testMapConfig() = MapConfig(
        width = 100.0,
        height = 100.0,
        countries = listOf(
            MapCountryConfig(
                id = "a",
                name = "A",
                path = "",
                connectedCountries = listOf("b"),
            ),
            MapCountryConfig(
                id = "b",
                name = "B",
                path = "",
                connectedCountries = listOf("a", "c"),
            ),
            MapCountryConfig(
                id = "c",
                name = "C",
                path = "",
                connectedCountries = listOf("b"),
            ),
        ),
    )

    private fun testCountries() = linkedMapOf(
        "a" to CountryState(ownerId = 0, troopCount = 3),
        "b" to CountryState(ownerId = 1, troopCount = 1),
        "c" to CountryState(ownerId = 0, troopCount = 1),
    )

    private fun testGameState(
        countries: Map<String, CountryState> = testCountries(),
        actions: List<GameAction> = emptyList(),
        startingResources: Int = 3,
    ): GameState = GameState(
        players = mapOf(
            0 to PlayerState(id = 0, colorArgb = 0xFFE53935.toInt()),
            1 to PlayerState(id = 1, colorArgb = 0xFF1E88E5.toInt()),
        ),
        playerOrder = listOf(0, 1),
        initialMap = countries,
        turns = listOf(
            PlayerTurn(
                turnIndex = 0,
                roundNumber = 1,
                playerId = 0,
                startingMap = countries,
                startingResources = startingResources,
                resourceGain = 3,
                actions = actions,
            )
        ),
    )
}

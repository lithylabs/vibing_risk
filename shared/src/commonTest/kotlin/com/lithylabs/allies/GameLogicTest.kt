package com.lithylabs.allies

import kotlin.random.*
import kotlin.test.*

class GameLogicTest {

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
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = Random(1),
        )
        val attackAction = updatedState.turns.single().actions.last() as GameAction.AttackCountry
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertTrue(attackAction.conquered)
        assertEquals(3, attackAction.attackerTroops)
        assertEquals(1, attackAction.defenderTroops)
        assertEquals(2, attackAction.availableAttackers)
        assertEquals(2, attackAction.combatTroops)
        assertEquals(1.0, attackAction.winProbability)
        assertEquals(1, attackAction.defenderLosses)
        assertEquals(2, attackAction.attackerLosses + attackAction.movedTroops)
        assertEquals(0, currentState.map.getValue("b").ownerId)
        assertTrue(currentState.map.getValue("b").troopCount in 1..2)
        assertEquals(1, currentState.map.getValue("a").troopCount)
    }

    @Test
    fun `attack caps combat troops at two times defender troops`() {
        val countries = linkedMapOf(
            "a" to CountryState(ownerId = 0, troopCount = 201),
            "b" to CountryState(ownerId = 1, troopCount = 10),
            "c" to CountryState(ownerId = 0, troopCount = 1),
        )
        val gameState = testGameState(
            countries = countries,
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        )

        val updatedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = Random(1),
        )
        val attackAction = updatedState.turns.single().actions.last() as GameAction.AttackCountry
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertTrue(attackAction.conquered)
        assertEquals(200, attackAction.availableAttackers)
        assertEquals(20, attackAction.combatTroops)
        assertEquals(1.0, attackAction.winProbability)
        assertEquals(10, attackAction.defenderLosses)
        assertEquals(200, attackAction.attackerLosses + attackAction.movedTroops)
        assertEquals(1, currentState.map.getValue("a").troopCount)
        assertEquals(attackAction.movedTroops, currentState.map.getValue("b").troopCount)
    }

    @Test
    fun `conquered moved troops can be updated after attack resolution`() {
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        )
        val attackedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.AttackCountry(
                actionIndex = 1,
                attackerCountry = "a",
                defenderCountry = "b",
            ),
            random = Random(1),
        )

        val updatedState = GameLogic.updateConqueredMovedTroops(
            gameState = attackedState,
            actionIndex = 1,
            movedTroops = 1,
        )
        val attackAction = updatedState.turns.single().actions.last() as GameAction.AttackCountry
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertEquals(1, attackAction.movedTroops)
        assertEquals(1, currentState.map.getValue("b").troopCount)
        assertEquals(
            attackAction.attackerTroops - attackAction.attackerLosses - 1,
            currentState.map.getValue("a").troopCount,
        )
    }

    @Test
    fun `incorporateUpdate replaces matching turn with server version`() {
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
    fun `fortify allows countries connected through ownership`() {
        val gameState = testGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = 0, troopCount = 3),
                "b" to CountryState(ownerId = 0, troopCount = 1),
                "c" to CountryState(ownerId = 0, troopCount = 1),
            ),
            actions = listOf(
                GameAction.EndDraft(actionIndex = 0),
                GameAction.EndAttack(actionIndex = 1),
            ),
            startingResources = 0,
        )

        val updatedState = GameLogic.applyAction(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = GameAction.FortifyCountry(
                actionIndex = 2,
                sourceCountry = "a",
                targetCountry = "c",
            ),
        )
        val currentState = GameLogic.projectCurrentState(updatedState)

        assertEquals(2, currentState.map.getValue("a").troopCount)
        assertEquals(2, currentState.map.getValue("c").troopCount)
    }
}

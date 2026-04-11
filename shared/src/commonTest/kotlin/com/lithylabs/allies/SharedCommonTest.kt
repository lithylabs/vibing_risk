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
        assertEquals(mapConfig.countries.size, gameState.countries.size)
        assertTrue(gameState.countries.keys.containsAll(mapConfig.countries.map { it.id }))
        playerIds.forEach { playerId ->
            val countries = gameState.countries.values.filter { it.ownerId == playerId }
            assertTrue(countries.isNotEmpty())
            assertEquals(16, countries.sumOf { it.troopCount })
        }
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
                playerIds = listOf(0),
                initialTroopsPerPlayer = 4,
                random = Random(1),
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }
}

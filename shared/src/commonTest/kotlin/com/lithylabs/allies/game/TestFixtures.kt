package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.game.model.*

fun testMapConfig() = MapConfig(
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

fun testCountries() = linkedMapOf(
    "a" to CountryState(ownerId = 0, troopCount = 3),
    "b" to CountryState(ownerId = 1, troopCount = 1),
    "c" to CountryState(ownerId = 0, troopCount = 1),
)

fun testGameState(
    countries: Map<String, CountryState> = testCountries(),
    actions: List<GameAction> = emptyList(),
    startingResources: Int = 3,
): GameState {
    var gameState = GameState(
        players = mapOf(
            0 to PlayerState(id = 0, colorPaletteIndex = 0),
            1 to PlayerState(id = 1, colorPaletteIndex = 1),
        ),
        playerOrder = listOf(0, 1),
        map = countries,
        turnIndex = 0,
        roundNumber = 1,
        currentPlayerId = 0,
        phase = TurnPhase.Draft,
        resources = startingResources,
        resourceGain = 3,
    )
    var actionHistory = emptyList<GameAction>()
    actions.forEach { action ->
        val applied = GameLogic.applyActionWithActions(
            gameState = gameState,
            mapConfig = testMapConfig(),
            action = action,
            actionHistory = actionHistory,
        )
        gameState = applied.gameState
        actionHistory = actionHistory + applied.actions
    }
    return gameState
}

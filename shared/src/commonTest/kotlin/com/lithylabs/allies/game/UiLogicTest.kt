package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.ui.*
import kotlin.test.*

class UiLogicTest {

    @Test
    fun `attack click targets before attacking`() {
        val gameState = testGameState(
            actions = listOf(GameAction.EndDraft(actionIndex = 0)),
            startingResources = 0,
        )
        val currentState = GameProjector.projectView(GameProjector.projectCurrentState(gameState), gameState.currentPlayerId)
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
        assertEquals(GameAction.AttackCountry(2, "a", "b"), attackResult.action)
    }

    @Test
    fun `draft click adjusts draft troops and selects country`() {
        val gameState = testGameState()
        val currentState = GameProjector.projectView(GameProjector.projectCurrentState(gameState), gameState.currentPlayerId)

        val result = UiLogic.clickCountry(
            uiState = UiState(troopSliderValue = 2),
            currentState = currentState,
            mapConfig = testMapConfig(),
            country = "a",
            actionIndex = 0,
        )

        assertEquals(UiState(selectedCountry = "a", troopSliderValue = 2), result.uiState)
        assertEquals(GameAction.AdjustDraftTroops(0, "a", 2), result.action)
    }

    @Test
    fun `draft click selects owned country without adjusting when resources are spent`() {
        val gameState = testGameState(startingResources = 0)
        val currentState = GameProjector.projectView(GameProjector.projectCurrentState(gameState), gameState.currentPlayerId)

        val result = UiLogic.clickCountry(
            uiState = UiState(troopSliderValue = 2),
            currentState = currentState,
            mapConfig = testMapConfig(),
            country = "a",
            actionIndex = 0,
        )

        assertEquals(UiState(selectedCountry = "a", troopSliderValue = 2), result.uiState)
        assertNull(result.action)
    }

    @Test
    fun `fortify targets country after selecting two owned countries`() {
        val gameState = testGameState(
            countries = testCountries() + ("b" to CountryState(ownerId = "0", troopCount = 1)),
            actions = listOf(
                GameAction.EndDraft(actionIndex = 0),
                GameAction.EndAttack(actionIndex = 1),
            ),
            startingResources = 0,
        )
        val currentState = GameProjector.projectView(GameProjector.projectCurrentState(gameState), gameState.currentPlayerId)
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

        assertEquals(UiState(selectedCountry = "a", targetCountry = "b", troopSliderValue = 2), fortifyResult.uiState)
        assertEquals(GameAction.TargetFortifyCountry(2, "a", "b"), fortifyResult.action)
    }

    @Test
    fun `fortify does not select source country with one troop`() {
        val gameState = testGameState(
            countries = testCountries() + ("a" to CountryState(ownerId = "0", troopCount = 1)),
            actions = listOf(
                GameAction.EndDraft(actionIndex = 0),
                GameAction.EndAttack(actionIndex = 1),
            ),
            startingResources = 0,
        )
        val currentState = GameProjector.projectView(GameProjector.projectCurrentState(gameState), gameState.currentPlayerId)

        val result = UiLogic.clickCountry(
            uiState = UiState(),
            currentState = currentState,
            mapConfig = testMapConfig(),
            country = "a",
            actionIndex = 2,
        )

        assertEquals(UiState(), result.uiState)
        assertNull(result.action)
    }

    @Test
    fun `fortify allows countries connected through ownership`() {
        val gameState = testGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 3),
                "b" to CountryState(ownerId = "0", troopCount = 1),
                "c" to CountryState(ownerId = "0", troopCount = 1),
            ),
            actions = listOf(
                GameAction.EndDraft(actionIndex = 0),
                GameAction.EndAttack(actionIndex = 1),
            ),
            startingResources = 0,
        )
        val currentState = GameProjector.projectView(GameProjector.projectCurrentState(gameState), gameState.currentPlayerId)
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
            country = "c",
            actionIndex = 2,
        )

        assertEquals(UiState(selectedCountry = "a", targetCountry = "c", troopSliderValue = 2), fortifyResult.uiState)
        assertEquals(GameAction.TargetFortifyCountry(2, "a", "c"), fortifyResult.action)
    }
}

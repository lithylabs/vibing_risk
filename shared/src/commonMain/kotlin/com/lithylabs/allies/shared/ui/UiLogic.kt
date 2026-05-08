package com.lithylabs.allies.shared.ui

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

object UiLogic {
    fun clickCountry(
        uiState: UiState,
        currentState: GameView,
        mapConfig: MapConfig,
        country: String,
        actionIndex: Int,
        isDoubleClick: Boolean = false,
    ): UiLogicResult {
        val countryState = currentState.map.getValue(country)
        return when (currentState.phase) {
            TurnPhase.Draft -> clickDraftCountry(uiState, currentState, country, countryState, actionIndex)
            TurnPhase.Attack -> clickAttackCountry(uiState, currentState, mapConfig, country, countryState, actionIndex, isDoubleClick)
            TurnPhase.Fortify -> clickFortifyCountry(uiState, currentState, mapConfig, country, countryState, actionIndex)
        }
    }

    private fun clickDraftCountry(
        uiState: UiState,
        currentState: GameView,
        country: String,
        countryState: CountryView,
        actionIndex: Int,
    ): UiLogicResult {
        if (countryState.ownerId != currentState.playerId) {
            return UiLogicResult(uiState)
        }

        val updatedUiState = uiState.copy(
            selectedCountry = country,
            targetCountry = null,
        )
        if (currentState.resources <= 0) {
            return UiLogicResult(updatedUiState)
        }

        val draftedTroops = uiState.troopSliderValue.coerceIn(1, currentState.resources)
        return UiLogicResult(
            uiState = updatedUiState,
            action = GameAction.AdjustDraftTroops(
                actionIndex = actionIndex,
                country = country,
                numberTroops = draftedTroops,
            ),
        )
    }

    private fun clickAttackCountry(
        uiState: UiState,
        currentState: GameView,
        mapConfig: MapConfig,
        country: String,
        countryState: CountryView,
        actionIndex: Int,
        isDoubleClick: Boolean,
    ): UiLogicResult {
        if (countryState.ownerId == currentState.playerId) {
            return UiLogicResult(
                uiState = uiState.copy(
                    selectedCountry = country,
                    targetCountry = null,
                ),
            )
        }

        val selectedCountry = uiState.selectedCountry ?: return UiLogicResult(uiState)
        val selectedCountryState = currentState.map.getValue(selectedCountry)
        if (selectedCountryState.ownerId != currentState.playerId || selectedCountryState.troopCount <= 1) {
            return UiLogicResult(UiState())
        }
        if (!MapLogic.areAdjacent(mapConfig, selectedCountry, country)) {
            return UiLogicResult(uiState)
        }

        if (isDoubleClick || uiState.targetCountry == country) {
            return UiLogicResult(
                uiState = uiState.copy(targetCountry = country),
                action = GameAction.AttackCountry(
                    actionIndex = actionIndex,
                    attackerCountry = selectedCountry,
                    defenderCountry = country,
                ),
            )
        }

        return UiLogicResult(
            uiState = uiState.copy(targetCountry = country),
            action = GameAction.TargetCountry(
                actionIndex = actionIndex,
                sourceCountry = selectedCountry,
                targetCountry = country,
            ),
        )
    }

    private fun clickFortifyCountry(
        uiState: UiState,
        currentState: GameView,
        mapConfig: MapConfig,
        country: String,
        countryState: CountryView,
        actionIndex: Int,
    ): UiLogicResult {
        if (countryState.ownerId != currentState.playerId) {
            return UiLogicResult(uiState)
        }

        val selectedCountry = uiState.selectedCountry
        if (selectedCountry == null || selectedCountry == country) {
            if (countryState.troopCount <= 1) {
                return UiLogicResult(uiState)
            }
            return UiLogicResult(
                uiState = uiState.copy(
                    selectedCountry = country,
                    targetCountry = null,
                    troopSliderValue = maxFortifyTroops(countryState),
                ),
            )
        }

        val selectedCountryState = currentState.map.getValue(selectedCountry)
        if (selectedCountryState.ownerId != currentState.playerId || selectedCountryState.troopCount <= 1) {
            if (countryState.troopCount <= 1) {
                return UiLogicResult(uiState)
            }
            return UiLogicResult(
                uiState = uiState.copy(
                    selectedCountry = country,
                    targetCountry = null,
                    troopSliderValue = maxFortifyTroops(countryState),
                ),
            )
        }
        val connectedOwnedCountryIds = MapLogic.connectedOwnedCountryIds(
            mapConfig = mapConfig,
            countries = currentState.map,
            sourceCountry = selectedCountry,
        )
        if (country !in connectedOwnedCountryIds) {
            if (countryState.troopCount <= 1) {
                return UiLogicResult(uiState)
            }
            return UiLogicResult(
                uiState = uiState.copy(
                    selectedCountry = country,
                    targetCountry = null,
                    troopSliderValue = maxFortifyTroops(countryState),
                ),
            )
        }

        val maxTroops = maxFortifyTroops(selectedCountryState)
        return UiLogicResult(
            uiState = uiState.copy(
                targetCountry = country,
                troopSliderValue = maxTroops,
            ),
            action = GameAction.TargetFortifyCountry(
                actionIndex = actionIndex,
                sourceCountry = selectedCountry,
                targetCountry = country,
            ),
        )
    }

    private fun maxFortifyTroops(countryState: CountryView): Int = maxOf(1, countryState.troopCount - 1)
}

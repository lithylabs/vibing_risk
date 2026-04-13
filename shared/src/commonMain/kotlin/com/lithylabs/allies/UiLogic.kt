package com.lithylabs.allies

data class UiLogicResult(
    val uiState: UiState,
    val action: GameAction? = null,
)

object UiLogic {
    fun clickCountry(
        uiState: UiState,
        currentState: CurrentState,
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
        currentState: CurrentState,
        country: String,
        countryState: CountryState,
        actionIndex: Int,
    ): UiLogicResult {
        if (countryState.ownerId != currentState.playerId || currentState.resources <= 0) {
            return UiLogicResult(uiState)
        }

        return UiLogicResult(
            uiState = UiState(),
            action = GameAction.PlaceTroops(
                actionIndex = actionIndex,
                country = country,
                numberTroops = 1,
            ),
        )
    }

    private fun clickAttackCountry(
        uiState: UiState,
        currentState: CurrentState,
        mapConfig: MapConfig,
        country: String,
        countryState: CountryState,
        actionIndex: Int,
        isDoubleClick: Boolean,
    ): UiLogicResult {
        if (countryState.ownerId == currentState.playerId) {
            return UiLogicResult(
                uiState = UiState(selectedCountry = country),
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
        currentState: CurrentState,
        mapConfig: MapConfig,
        country: String,
        countryState: CountryState,
        actionIndex: Int,
    ): UiLogicResult {
        if (countryState.ownerId != currentState.playerId) {
            return UiLogicResult(uiState)
        }

        val selectedCountry = uiState.selectedCountry
        if (selectedCountry == null || selectedCountry == country) {
            return UiLogicResult(
                uiState = UiState(selectedCountry = country),
            )
        }

        val selectedCountryState = currentState.map.getValue(selectedCountry)
        if (selectedCountryState.ownerId != currentState.playerId || selectedCountryState.troopCount <= 1) {
            return UiLogicResult(
                uiState = UiState(selectedCountry = country),
            )
        }
        val connectedOwnedCountryIds = MapLogic.connectedOwnedCountryIds(
            mapConfig = mapConfig,
            countries = currentState.map,
            sourceCountry = selectedCountry,
        )
        if (country !in connectedOwnedCountryIds) {
            return UiLogicResult(
                uiState = UiState(selectedCountry = country),
            )
        }

        return UiLogicResult(
            uiState = uiState.copy(targetCountry = country),
            action = GameAction.FortifyCountry(
                actionIndex = actionIndex,
                sourceCountry = selectedCountry,
                targetCountry = country,
            ),
        )
    }

}

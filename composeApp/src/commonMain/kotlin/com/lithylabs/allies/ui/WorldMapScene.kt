package com.lithylabs.allies.ui

import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.*
import com.lithylabs.allies.game.*
import com.pandulapeter.kubriko.actor.traits.*
import com.pandulapeter.kubriko.types.*

class WorldMapScene(
    private val worldMap: MapConfig,
    private var currentState: GameState,
    private val players: Map<Int, PlayerState>,
    private val textMeasurer: TextMeasurer,
) {
    private val geometry = WorldMapGeometry(worldMap)
    private val countryActors = geometry.countries.associate { shape ->
        val countryState = currentState.map.getValue(shape.country.id)
        val ownerColor = Color(players.getValue(countryState.ownerId).colorArgb)
        shape.country.id to CountryActor(
            shape = shape,
            geometry = geometry,
            initialDisplayState = CountryDisplayState(
                ownerColor = ownerColor,
                isSelected = false,
                isTargeted = false,
                isHighlighted = false,
            ),
        )
    }
    private val troopLabelActors = geometry.countries.associate { shape ->
        val countryState = currentState.map.getValue(shape.country.id)
        val ownerColor = Color(players.getValue(countryState.ownerId).colorArgb)
        shape.country.id to TroopLabelActor(
            shape = shape,
            geometry = geometry,
            textMeasurer = textMeasurer,
            initialDisplayState = TroopLabelDisplayState(
                ownerColor = ownerColor,
                troopCount = countryState.troopCount,
            ),
        )
    }

    val actors: List<Visible> = countryActors.values.toList() + troopLabelActors.values.toList()

    fun createDraftTroopPopupActor(
        countryId: String,
        delta: Int,
        onFinished: (DraftTroopPopupActor) -> Unit,
    ): DraftTroopPopupActor? {
        val shape = geometry.countryById[countryId] ?: return null
        return DraftTroopPopupActor(
            shape = shape,
            geometry = geometry,
            delta = delta,
            textMeasurer = textMeasurer,
            onFinished = onFinished,
        )
    }

    fun update(
        currentState: GameState,
        uiState: UiState,
    ) {
        this.currentState = currentState

        val selectedCountryId = uiState.selectedCountry
        val targetCountryId = uiState.targetCountry
        val highlightedCountryIds = highlightedCountryIds(selectedCountryId)

        countryActors.forEach { (countryId, actor) ->
            val countryState = currentState.map.getValue(countryId)
            actor.update(
                CountryDisplayState(
                    ownerColor = Color(players.getValue(countryState.ownerId).colorArgb),
                    isSelected = countryId == selectedCountryId,
                    isTargeted = countryId == targetCountryId,
                    isHighlighted = countryId in highlightedCountryIds,
                )
            )
        }
        troopLabelActors.forEach { (countryId, actor) ->
            val countryState = currentState.map.getValue(countryId)
            actor.update(
                TroopLabelDisplayState(
                    ownerColor = Color(players.getValue(countryState.ownerId).colorArgb),
                    troopCount = countryState.troopCount,
                )
            )
        }
    }

    fun countryIdAt(sceneOffset: SceneOffset): String? = geometry.countryIdAt(sceneOffset)

    private fun highlightedCountryIds(selectedCountryId: String?): Set<String> {
        if (selectedCountryId == null) return emptySet()
        return when (currentState.phase) {
            TurnPhase.Draft -> emptySet()
            TurnPhase.Attack -> geometry.countryById[selectedCountryId]
                ?.country
                ?.connectedCountries
                ?.toSet()
                ?: emptySet()

            TurnPhase.Fortify -> MapLogic.connectedOwnedCountryIds(
                mapConfig = worldMap,
                countries = currentState.map,
                sourceCountry = selectedCountryId,
            ) - selectedCountryId
        }
    }
}

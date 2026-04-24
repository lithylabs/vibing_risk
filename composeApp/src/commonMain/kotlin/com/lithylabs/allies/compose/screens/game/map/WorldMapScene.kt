package com.lithylabs.allies.compose.screens.game.map

import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import com.lithylabs.allies.shared.ui.*
import com.pandulapeter.kubriko.actor.traits.*
import com.pandulapeter.kubriko.types.*

class WorldMapScene(
    private val worldMap: MapConfig,
    private var currentState: GameView,
    players: List<PlayerView>,
    private val textMeasurer: TextMeasurer,
) {
    private val geometry = WorldMapGeometry(worldMap)
    private val playerById = players.associateBy(PlayerView::id)
    private var latestUiState = UiState()
    private var latestDraftedTroopsByCountry: Map<String, Int> = emptyMap()
    private var attackSelectionHold: AttackSelectionHold? = null
    private val countryActors = geometry.countries.associate { shape ->
        val countryState = currentState.map.getValue(shape.country.id)
        val playerColors = PlayerColorPalettes.colorsFor(playerById.getValue(countryState.ownerId))
        shape.country.id to CountryActor(
            shape = shape,
            geometry = geometry,
            initialDisplayState = CountryDisplayState(
                baseColor = Color(playerColors.baseArgb),
                highlightColor = Color(playerColors.highlightArgb),
                darkColor = Color(playerColors.darkArgb),
                targetBorderColor = null,
                isSelected = false,
                isTargeted = false,
                isHighlighted = false,
                draftedTroops = 0,
            ),
        )
    }
    private val troopLabelActors = geometry.countries.associate { shape ->
        val countryState = currentState.map.getValue(shape.country.id)
        val playerColors = PlayerColorPalettes.colorsFor(playerById.getValue(countryState.ownerId))
        shape.country.id to TroopLabelActor(
            shape = shape,
            geometry = geometry,
            textMeasurer = textMeasurer,
            initialDisplayState = TroopLabelDisplayState(
                baseColor = Color(playerColors.baseArgb),
                textColor = Color(playerColors.textArgb),
                troopCount = countryState.troopCount,
            ),
        )
    }

    val actors: List<Visible> = countryActors.values.toList() + troopLabelActors.values.toList()

    fun createDraftTroopPopupActor(
        countryId: String,
        delta: Int,
        animationDurationMillis: Float,
        onFinished: (DraftTroopPopupActor) -> Unit,
    ): DraftTroopPopupActor? {
        val shape = geometry.countryById[countryId] ?: return null
        return DraftTroopPopupActor(
            shape = shape,
            geometry = geometry,
            delta = delta,
            animationDurationMillis = animationDurationMillis,
            textMeasurer = textMeasurer,
            onFinished = onFinished,
        )
    }

    fun createPlayerStartActor(
        playerId: Int,
        isLocalPlayer: Boolean,
        animationDurationMillis: Float,
        onFinished: (PlayerStartActor) -> Unit,
    ): PlayerStartActor? {
        val player = playerById[playerId] ?: return null
        val playerColors = PlayerColorPalettes.colorsFor(player)
        return PlayerStartActor(
            geometry = geometry,
            worldWidth = worldMap.width.toFloat(),
            worldHeight = worldMap.height.toFloat(),
            playerLabel = if (isLocalPlayer) "Your turn" else "Player ${playerId + 1}",
            playerColor = Color(playerColors.baseArgb),
            textColor = Color(playerColors.textArgb),
            animationDurationMillis = animationDurationMillis,
            textMeasurer = textMeasurer,
            onFinished = onFinished,
        )
    }

    fun createTargetCountryArrowActor(
        sourceCountryId: String,
        targetCountryId: String,
    ): TargetCountryArrowActor? {
        val sourceShape = geometry.countryById[sourceCountryId] ?: return null
        val targetShape = geometry.countryById[targetCountryId] ?: return null
        return TargetCountryArrowActor(
            sourceShape = sourceShape,
            targetShape = targetShape,
            geometry = geometry,
        )
    }

    fun createFortifyRouteActor(
        sourceCountryId: String,
        targetCountryId: String,
    ): FortifyRouteActor? {
        val route = shortestOwnedRoute(sourceCountryId, targetCountryId)
            .map { countryId -> geometry.countryById[countryId] ?: return null }
        if (route.size < 2) {
            return null
        }
        return FortifyRouteActor(
            routeShapes = route,
            geometry = geometry,
        )
    }

    fun createAttackSelectionHoldActor(
        attackerCountryId: String,
        defenderCountryId: String,
        targetBorderColor: Color?,
        animationDurationMillis: Float,
        onFinished: (AttackSelectionHoldActor) -> Unit,
    ): AttackSelectionHoldActor {
        holdAttackSelection(attackerCountryId, defenderCountryId, targetBorderColor)
        return AttackSelectionHoldActor(
            geometry = geometry,
            attackerCountryId = attackerCountryId,
            defenderCountryId = defenderCountryId,
            animationDurationMillis = animationDurationMillis,
            worldMapScene = this,
            onFinished = onFinished,
        )
    }

    fun update(
        currentState: GameView,
        uiState: UiState,
        draftedTroopsByCountry: Map<String, Int>,
    ) {
        this.currentState = currentState
        latestUiState = uiState
        latestDraftedTroopsByCountry = draftedTroopsByCountry
        updateActors()
    }

    fun holdAttackSelection(
        attackerCountryId: String,
        defenderCountryId: String,
        targetBorderColor: Color?,
    ) {
        attackSelectionHold = AttackSelectionHold(
            attackerCountryId = attackerCountryId,
            defenderCountryId = defenderCountryId,
            targetBorderColor = targetBorderColor,
        )
        updateActors()
    }

    fun clearAttackSelectionHold(
        attackerCountryId: String,
        defenderCountryId: String,
    ) {
        if (attackSelectionHold?.attackerCountryId == attackerCountryId &&
            attackSelectionHold?.defenderCountryId == defenderCountryId
        ) {
            attackSelectionHold = null
            updateActors()
        }
    }

    private fun updateActors() {
        val selectedCountryId = latestUiState.selectedCountry ?: attackSelectionHold?.attackerCountryId
        val targetCountryId = latestUiState.targetCountry ?: attackSelectionHold?.defenderCountryId
        val highlightedCountryIds = highlightedCountryIds(selectedCountryId)
        val selectedCountryDarkColor = selectedCountryId
            ?.let { currentState.map[it]?.ownerId }
            ?.let { ownerId -> playerById[ownerId] }
            ?.let { player -> Color(PlayerColorPalettes.colorsFor(player).darkArgb) }
        val heldTargetBorderColor = attackSelectionHold?.targetBorderColor

        countryActors.forEach { (countryId, actor) ->
            val countryState = currentState.map.getValue(countryId)
            val playerColors = PlayerColorPalettes.colorsFor(playerById.getValue(countryState.ownerId))
            actor.update(
                CountryDisplayState(
                    baseColor = Color(playerColors.baseArgb),
                    highlightColor = Color(playerColors.highlightArgb),
                    darkColor = Color(playerColors.darkArgb),
                    targetBorderColor = if (countryId == targetCountryId) {
                        heldTargetBorderColor ?: selectedCountryDarkColor
                    } else {
                        null
                    },
                    isSelected = countryId == selectedCountryId,
                    isTargeted = countryId == targetCountryId,
                    isHighlighted = countryId in highlightedCountryIds,
                    draftedTroops = latestDraftedTroopsByCountry[countryId] ?: 0,
                )
            )
        }
        troopLabelActors.forEach { (countryId, actor) ->
            val countryState = currentState.map.getValue(countryId)
            val playerColors = PlayerColorPalettes.colorsFor(playerById.getValue(countryState.ownerId))
            actor.update(
                TroopLabelDisplayState(
                    baseColor = Color(playerColors.baseArgb),
                    textColor = Color(playerColors.textArgb),
                    troopCount = countryState.troopCount,
                )
            )
        }
    }

    fun countryIdAt(sceneOffset: SceneOffset): String? = geometry.countryIdAt(sceneOffset)

    fun darkColorForPlayer(playerId: Int): Color? =
        playerById[playerId]?.let { player -> Color(PlayerColorPalettes.colorsFor(player).darkArgb) }

    private fun shortestOwnedRoute(
        sourceCountryId: String,
        targetCountryId: String,
    ): List<String> {
        val ownerId = currentState.map[sourceCountryId]?.ownerId ?: return emptyList()
        if (currentState.map[targetCountryId]?.ownerId != ownerId) return emptyList()

        val previousCountryById = mutableMapOf<String, String?>()
        val pending = ArrayDeque<String>()
        previousCountryById[sourceCountryId] = null
        pending.add(sourceCountryId)

        while (pending.isNotEmpty()) {
            val countryId = pending.removeFirst()
            if (countryId == targetCountryId) {
                break
            }
            MapLogic.adjacentCountryIds(worldMap, countryId)
                .filter { adjacentCountryId -> currentState.map[adjacentCountryId]?.ownerId == ownerId }
                .filterNot { adjacentCountryId -> adjacentCountryId in previousCountryById }
                .forEach { adjacentCountryId ->
                    previousCountryById[adjacentCountryId] = countryId
                    pending.add(adjacentCountryId)
                }
        }

        if (targetCountryId !in previousCountryById) {
            return emptyList()
        }

        val route = mutableListOf<String>()
        var countryId: String? = targetCountryId
        while (countryId != null) {
            route += countryId
            countryId = previousCountryById[countryId]
        }
        return route.asReversed()
    }

    private fun highlightedCountryIds(selectedCountryId: String?): Set<String> {
        if (selectedCountryId == null) return emptySet()
        val selectedCountryState = currentState.map[selectedCountryId] ?: return emptySet()
        return when (currentState.phase) {
            TurnPhase.Draft -> emptySet()
            TurnPhase.Attack -> {
                if (selectedCountryState.ownerId != currentState.playerId || selectedCountryState.troopCount <= 1) {
                    return emptySet()
                }
                MapLogic.adjacentCountryIds(worldMap, selectedCountryId)
                    .filter { countryId -> currentState.map[countryId]?.ownerId != currentState.playerId }
                    .toSet()
            }

            TurnPhase.Fortify -> MapLogic.connectedOwnedCountryIds(
                mapConfig = worldMap,
                countries = currentState.map,
                sourceCountry = selectedCountryId,
            ) - selectedCountryId
        }
    }

    private data class AttackSelectionHold(
        val attackerCountryId: String,
        val defenderCountryId: String,
        val targetBorderColor: Color?,
    )
}

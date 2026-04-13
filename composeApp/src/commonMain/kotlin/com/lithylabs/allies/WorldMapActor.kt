package com.lithylabs.allies

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.pandulapeter.kubriko.actor.body.*
import com.pandulapeter.kubriko.actor.traits.*
import com.pandulapeter.kubriko.helpers.extensions.*
import com.pandulapeter.kubriko.types.*

class WorldMapActor(
    private val worldMap: MapConfig,
    private var currentState: CurrentState,
    private val players: Map<Int, PlayerState>,
    private val textMeasurer: TextMeasurer,
) : Visible {
    companion object {
        private const val SELECTED_COUNTRY_SCALE = 1.05f
        private const val TROOP_BOX_HORIZONTAL_PADDING = 3f
        private const val TROOP_BOX_VERTICAL_PADDING = 1.5f
        private const val TROOP_BOX_CORNER_RADIUS = 2f
        private const val TROOP_SHADOW_OFFSET = 1.2f
        private val TROOP_TEXT_STYLE = TextStyle(
            color = Color.White,
            fontSize = 6.sp,
        )
    }

    override val shouldClip = false

    override val body = BoxBody(
        initialPosition = SceneOffset.Zero,
        initialSize = SceneSize(worldMap.width.toFloat().sceneUnit, worldMap.height.toFloat().sceneUnit),
        initialPivot = SceneOffset((worldMap.width.toFloat() / 2f).sceneUnit, (worldMap.height.toFloat() / 2f).sceneUnit),
    )

    private val countryStroke = Stroke(width = 1f)
    private var uiState = UiState()
    private val countries = worldMap.countries.map { country ->
        val path = PathParser().parsePathString(country.path).toPath()
        CountryShape(
            country = country,
            path = path,
            hitTester = PathHitTester(path),
            center = path.getBounds().center,
        )
    }

    fun update(
        currentState: CurrentState,
        uiState: UiState,
    ) {
        this.currentState = currentState
        this.uiState = uiState
    }

    fun countryIdAt(sceneOffset: SceneOffset): String? {
        val localOffset = sceneOffset.raw - body.position.raw + body.pivot.raw
        return countries
            .firstOrNull { it.hitTester.contains(localOffset) }
            ?.country
            ?.id
    }

    override fun DrawScope.draw() {
        val selectedCountryId = uiState.selectedCountry
        val targetCountryId = uiState.targetCountry
        val selectedCountry = countries.firstOrNull { it.country.id == selectedCountryId }
        val connectedCountryIds = highlightedCountryIds(selectedCountryId)

        countries.forEach { country ->
            val countryState = currentState.map.getValue(country.country.id)
            val ownerColor = Color(players.getValue(countryState.ownerId).colorArgb)
            if (country.country.id !in connectedCountryIds && country.country.id != selectedCountryId && country.country.id != targetCountryId) {
                drawPath(
                    path = country.path,
                    color = ownerColor,
                    style = Fill,
                )
            }
            if (country.country.id in connectedCountryIds) {
                drawPath(
                    path = country.path,
                    color = lighten(ownerColor),
                    style = Fill,
                )
            }
            if (country.country.id == targetCountryId) {
                drawPath(
                    path = country.path,
                    color = lighten(ownerColor),
                    style = Fill,
                )
            }
            if (country.country.id != selectedCountryId && country.country.id != targetCountryId) {
                drawPath(
                    path = country.path,
                    color = Color(0xFF90A4AE),
                    style = countryStroke,
                )
            }
        }

        selectedCountry?.let { country ->
            val countryState = currentState.map.getValue(country.country.id)
            val selectedColor = Color(players.getValue(countryState.ownerId).colorArgb)
            withTransform({
                scale(
                    scaleX = SELECTED_COUNTRY_SCALE,
                    scaleY = SELECTED_COUNTRY_SCALE,
                    pivot = country.center,
                )
            }) {
                drawPath(
                    path = country.path,
                    color = selectedColor,
                    style = Fill,
                )
                drawPath(
                    path = country.path,
                    color = selectedColor,
                    style = countryStroke,
                )
            }
        }

        countries.forEach { country ->
            val countryState = currentState.map.getValue(country.country.id)
            val ownerColor = Color(players.getValue(countryState.ownerId).colorArgb)
            val troopText = countryState.troopCount.toString()
            val textLayoutResult = textMeasurer.measure(
                text = AnnotatedString(troopText),
                style = TROOP_TEXT_STYLE,
            )
            val boxTopLeft = Offset(
                x = country.center.x - textLayoutResult.size.width / 2f - TROOP_BOX_HORIZONTAL_PADDING,
                y = country.center.y - textLayoutResult.size.height / 2f - TROOP_BOX_VERTICAL_PADDING,
            )
            val boxSize = Size(
                width = textLayoutResult.size.width + TROOP_BOX_HORIZONTAL_PADDING * 2f,
                height = textLayoutResult.size.height + TROOP_BOX_VERTICAL_PADDING * 2f,
            )
            val cornerRadius = CornerRadius(TROOP_BOX_CORNER_RADIUS, TROOP_BOX_CORNER_RADIUS)
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.35f),
                topLeft = boxTopLeft + Offset(TROOP_SHADOW_OFFSET, TROOP_SHADOW_OFFSET),
                size = boxSize,
                cornerRadius = cornerRadius,
            )
            drawRoundRect(
                color = ownerColor,
                topLeft = boxTopLeft,
                size = boxSize,
                cornerRadius = cornerRadius,
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.82f),
                topLeft = boxTopLeft,
                size = boxSize,
                cornerRadius = cornerRadius,
                style = Stroke(width = 0.6f),
            )
            drawText(
                textLayoutResult = textLayoutResult,
                topLeft = Offset(
                    x = country.center.x - textLayoutResult.size.width / 2f,
                    y = country.center.y - textLayoutResult.size.height / 2f,
                ),
            )
        }
    }

    private data class CountryShape(
        val country: MapCountryConfig,
        val path: Path,
        val hitTester: PathHitTester,
        val center: Offset,
    )

    private fun lighten(color: Color): Color = lerp(color, Color.White, 0.45f)

    private fun highlightedCountryIds(selectedCountryId: String?): Set<String> {
        if (selectedCountryId == null) return emptySet()
        return when (currentState.phase) {
            TurnPhase.Draft -> emptySet()
            TurnPhase.Attack -> countries
                .firstOrNull { it.country.id == selectedCountryId }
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

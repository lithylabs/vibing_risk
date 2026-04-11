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
    worldMap: MapConfig,
    private val gameState: GameState,
    private val textMeasurer: TextMeasurer,
) : Visible {
    companion object {
        private const val SELECTED_COUNTRY_SCALE = 1.05f
        private val TROOP_TEXT_STYLE = TextStyle(
            color = Color.White,
            fontSize = 10.sp,
        )
    }

    override val shouldClip = false

    override val body = BoxBody(
        initialPosition = SceneOffset.Zero,
        initialSize = SceneSize(worldMap.width.toFloat().sceneUnit, worldMap.height.toFloat().sceneUnit),
        initialPivot = SceneOffset((worldMap.width.toFloat() / 2f).sceneUnit, (worldMap.height.toFloat() / 2f).sceneUnit),
    )

    private val countryStroke = Stroke(width = 1f)
    private val countries = worldMap.countries.map { country ->
        val path = PathParser().parsePathString(country.path).toPath()
        CountryShape(
            country = country,
            countryState = gameState.countries.getValue(country.id),
            path = path,
            hitTester = PathHitTester(path),
            center = path.getBounds().center,
        )
    }
    private var selectedCountryId: String? = null

    fun selectCountryAt(sceneOffset: SceneOffset) {
        val localOffset = sceneOffset.raw - body.position.raw + body.pivot.raw
        selectedCountryId = countries
            .firstOrNull { it.hitTester.contains(localOffset) }
            ?.country
            ?.id
    }

    override fun DrawScope.draw() {
        val selectedCountry = countries.firstOrNull { it.country.id == selectedCountryId }
        val connectedCountryIds = selectedCountry
            ?.country
            ?.connectedCountries
            ?.toSet()
            ?: emptySet()

        countries.forEach { country ->
            val ownerColor = Color(gameState.players.getValue(country.countryState.ownerId).colorArgb)
            if (country.country.id !in connectedCountryIds && country.country.id != selectedCountryId) {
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
            if (country.country.id != selectedCountryId) {
                drawPath(
                    path = country.path,
                    color = Color(0xFF90A4AE),
                    style = countryStroke,
                )
            }
        }

        selectedCountry?.let { country ->
            val selectedColor = Color(gameState.players.getValue(country.countryState.ownerId).colorArgb)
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
            val troopText = country.countryState.troopCount.toString()
            val textLayoutResult = textMeasurer.measure(
                text = AnnotatedString(troopText),
                style = TROOP_TEXT_STYLE,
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
        val countryState: CountryState,
        val path: Path,
        val hitTester: PathHitTester,
        val center: Offset,
    )

    private fun lighten(color: Color): Color = lerp(color, Color.White, 0.45f)
}

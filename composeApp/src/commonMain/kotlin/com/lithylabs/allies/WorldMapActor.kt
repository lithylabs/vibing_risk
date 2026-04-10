package com.lithylabs.allies

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.*
import com.pandulapeter.kubriko.actor.body.*
import com.pandulapeter.kubriko.actor.traits.*
import com.pandulapeter.kubriko.helpers.extensions.*
import com.pandulapeter.kubriko.types.*

class WorldMapActor(
    worldMap: MapConfig,
) : Visible {
    companion object {
        private const val SELECTED_COUNTRY_SCALE = 1.05f
        private val CONNECTED_COUNTRY_FILL = Color(0xFFFFCDD2)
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
            if (country.country.id in connectedCountryIds) {
                drawPath(
                    path = country.path,
                    color = CONNECTED_COUNTRY_FILL,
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
            withTransform({
                scale(
                    scaleX = SELECTED_COUNTRY_SCALE,
                    scaleY = SELECTED_COUNTRY_SCALE,
                    pivot = country.center,
                )
            }) {
                drawPath(
                    path = country.path,
                    color = Color.Red,
                    style = Fill,
                )
                drawPath(
                    path = country.path,
                    color = Color(0xFF90A4AE),
                    style = countryStroke,
                )
            }
        }
    }

    private data class CountryShape(
        val country: MapCountryConfig,
        val path: Path,
        val hitTester: PathHitTester,
        val center: androidx.compose.ui.geometry.Offset,
    )
}

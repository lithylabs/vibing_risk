package com.lithylabs.allies.ui

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import com.lithylabs.allies.game.*
import com.pandulapeter.kubriko.helpers.extensions.*
import com.pandulapeter.kubriko.types.*

class WorldMapGeometry(worldMap: MapConfig) {
    val bodySize = SceneSize(worldMap.width.toFloat().sceneUnit, worldMap.height.toFloat().sceneUnit)
    val bodyPivot = SceneOffset(
        (worldMap.width.toFloat() / 2f).sceneUnit,
        (worldMap.height.toFloat() / 2f).sceneUnit,
    )
    val countries = worldMap.countries.map { country ->
        val path = PathParser().parsePathString(country.path).toPath()
        CountryShape(
            country = country,
            path = path,
            hitTester = PathHitTester(path),
            center = path.getBounds().center,
        )
    }
    val countryById = countries.associateBy { it.country.id }

    fun countryIdAt(sceneOffset: SceneOffset): String? {
        val localOffset = sceneOffset.raw + bodyPivot.raw
        return countries
            .firstOrNull { it.hitTester.contains(localOffset) }
            ?.country
            ?.id
    }
}

data class CountryShape(
    val country: MapCountryConfig,
    val path: Path,
    val hitTester: PathHitTester,
    val center: Offset,
)

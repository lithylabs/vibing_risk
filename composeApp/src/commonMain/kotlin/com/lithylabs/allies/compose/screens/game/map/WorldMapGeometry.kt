package com.lithylabs.allies.compose.screens.game.map

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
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
        val bounds = path.getBounds()
        CountryShape(
            country = country,
            path = path,
            hitTester = PathHitTester(path),
            bounds = bounds,
            center = bounds.center,
        )
    }
    val countryById = countries.associateBy { it.country.id }

    fun countryIdAt(sceneOffset: SceneOffset): String? {
        val localOffset = sceneOffset.raw + bodyPivot.raw
        val boundingCandidates = countries.filter { country -> country.bounds.contains(localOffset) }
        if (boundingCandidates.isEmpty()) {
            return null
        }
        if (boundingCandidates.size == 1) {
            return boundingCandidates.single().country.id
        }
        val pathCandidate = boundingCandidates.firstOrNull { country -> country.hitTester.contains(localOffset) }
        if (pathCandidate != null) {
            return pathCandidate.country.id
        }
        return boundingCandidates
            .minBy { country -> (country.center - localOffset).getDistanceSquared() }
            .country
            .id
    }
}

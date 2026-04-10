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
    override val shouldClip = false

    override val body = BoxBody(
        initialPosition = SceneOffset.Zero,
        initialSize = SceneSize(worldMap.width.toFloat().sceneUnit, worldMap.height.toFloat().sceneUnit),
        initialPivot = SceneOffset((worldMap.width.toFloat() / 2f).sceneUnit, (worldMap.height.toFloat() / 2f).sceneUnit),
    )

    private val countryStroke = Stroke(width = 1f)
    private val countryPaths: List<Path> = worldMap.countries.map { country ->
        PathParser().parsePathString(country.path).toPath()
    }

    override fun DrawScope.draw() {
        countryPaths.forEach { path ->
            drawPath(
                path = path,
                color = Color(0xFF90A4AE),
                style = countryStroke,
            )
        }
    }
}

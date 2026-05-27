package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.compose.screens.game.map.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

@Composable
internal fun AttackResultSummary(
    result: CombatOverlayState.Result,
    playersById: Map<String, PlayerView>,
    modifier: Modifier = Modifier,
) {
    val attackerPalette = result.attackerPlayerId
        ?.let(playersById::get)
        ?.let(PlayerColorPalettes::colorsFor)
    val defenderPalette = result.defenderPlayerId
        ?.let(playersById::get)
        ?.let(PlayerColorPalettes::colorsFor)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = if (result.attackerWon) "Win" else "Loss",
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LossColumn(
                countryName = result.attackerCountryName,
                lossCount = result.attackerLosses,
                backgroundColor = attackerPalette?.let { Color(it.baseArgb) },
                contentColor = attackerPalette?.let { Color(it.textArgb) },
                modifier = Modifier.weight(1f),
            )
            LossColumn(
                countryName = result.defenderCountryName,
                lossCount = result.defenderLosses,
                backgroundColor = defenderPalette?.let { Color(it.baseArgb) },
                contentColor = defenderPalette?.let { Color(it.textArgb) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LossColumn(
    countryName: String,
    lossCount: Int,
    backgroundColor: Color?,
    contentColor: Color?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(
                color = backgroundColor ?: MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.extraSmall,
            )
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val resolvedContentColor = contentColor ?: MaterialTheme.colorScheme.onSurfaceVariant
        Text(
            text = countryName,
            style = MaterialTheme.typography.bodySmall,
            color = resolvedContentColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "-$lossCount",
            style = MaterialTheme.typography.titleMedium,
            color = resolvedContentColor,
            maxLines = 1,
        )
    }
}

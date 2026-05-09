package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

@Composable
internal fun RiskCardRow(
    cards: List<RiskCard>,
    countriesById: Map<String, MapCountryConfig>,
    selectedCardIds: Set<String>,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 68.dp,
    cardHeight: Dp = 96.dp,
    overlap: Dp = 10.dp,
    onCardClick: (RiskCard) -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeight + 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (cards.isEmpty()) {
            Text(
                text = "No cards",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(-overlap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                cards.forEachIndexed { index, card ->
                    RiskCardTile(
                        card = card,
                        country = card.countryId?.let(countriesById::get),
                        selected = card.id in selectedCardIds,
                        modifier = Modifier
                            .width(cardWidth)
                            .height(cardHeight)
                            .zIndex(index.toFloat()),
                        onClick = { onCardClick(card) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RiskCardTile(
    card: RiskCard,
    country: MapCountryConfig?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(2.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(8.dp),
    ) {
        val sectionBackground = MaterialTheme.colorScheme.surface
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(sectionBackground),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = card.symbol.label(),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(2f)
                    .background(sectionBackground),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (card.symbol == RiskCardSymbol.Wild) {
                        Text(
                            text = "Infantry\nCavalry\nArtillery",
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                        )
                    } else if (country != null) {
                        CountryPathPreview(pathData = country.path)
                    }
                }
                country?.takeIf { card.symbol != RiskCardSymbol.Wild }?.let { country ->
                    Text(
                        text = country.name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CountryPathPreview(pathData: String) {
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val bounds = path.getBounds()
        if (bounds.width <= 0f || bounds.height <= 0f) {
            return@Canvas
        }

        val scale = minOf(size.width / bounds.width, size.height / bounds.height)
        val dx = (size.width - bounds.width * scale) / 2f - bounds.left * scale
        val dy = (size.height - bounds.height * scale) / 2f - bounds.top * scale

        withTransform({
            translate(dx, dy)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            drawPath(
                path = path,
                color = Color(0xFF8D8D8D),
                style = Fill,
            )
        }
    }
}

private fun RiskCardSymbol.label(): String = when (this) {
    RiskCardSymbol.Infantry -> "Infantry"
    RiskCardSymbol.Cavalry -> "Cavalry"
    RiskCardSymbol.Artillery -> "Artillery"
    RiskCardSymbol.Wild -> "Wild"
}

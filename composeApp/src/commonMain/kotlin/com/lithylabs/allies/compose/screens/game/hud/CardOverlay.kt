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
import androidx.compose.ui.window.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

@Composable
internal fun CardButton(
    cardCount: Int,
    hasValidTrade: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        border = if (hasValidTrade) {
            BorderStroke(2.dp, Color(0xFF2E7D32))
        } else {
            ButtonDefaults.outlinedButtonBorder(enabled = true)
        },
        modifier = modifier,
    ) {
        Text("$cardCount Cards")
    }
}

@Composable
internal fun PlayerTurnDialog(
    cards: List<RiskCard>,
    mapConfig: MapConfig,
    playerColor: Color,
    troopGain: Int,
    nextTradeBonus: Int,
    phase: TurnPhase,
    inputEnabled: Boolean,
    onDismiss: () -> Unit,
    onTrade: (List<RiskCard>) -> Unit,
) {
    var selectedCardIds by remember(cards) { mutableStateOf(emptySet<String>()) }
    val countriesById = remember(mapConfig) { mapConfig.countries.associateBy(MapCountryConfig::id) }
    val selectedCards = cards.filter { card -> card.id in selectedCardIds }
    val canTradeSelection = inputEnabled &&
        phase == TurnPhase.Draft &&
        GameLogic.canTradeCards(selectedCards)
    val mustTradeCards = phase == TurnPhase.Draft &&
        cards.size >= GameLogic.FORCED_CARD_TRADE_HAND_SIZE
    val canDismiss = !mustTradeCards
    val hasTradeAvailable = GameLogic.firstTradeableSet(cards) != null

    Dialog(onDismissRequest = { if (canDismiss) onDismiss() }) {
        Surface(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 560.dp)
                .heightIn(max = 640.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = MaterialTheme.shapes.medium,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(playerColor)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Your Turn",
                        style = MaterialTheme.typography.titleLarge,
                        color = readableContentColor(playerColor),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Draft troops",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "You received $troopGain troops.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        enabled = canDismiss,
                    ) {
                        Text("Close")
                    }
                }

                Text(
                    text = cardAvailabilityMessage(
                        cardCount = cards.size,
                        hasValidTrade = hasTradeAvailable,
                        mustTradeCards = mustTradeCards,
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cardAvailabilityColor(
                        hasValidTrade = hasTradeAvailable,
                        mustTradeCards = mustTradeCards,
                    ),
                )

                if (cards.isEmpty()) {
                    Text(
                        text = "No cards",
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        cards.chunked(3).forEach { rowCards ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowCards.forEach { card ->
                                    RiskCardTile(
                                        card = card,
                                        country = card.countryId?.let(countriesById::get),
                                        selected = card.id in selectedCardIds,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            selectedCardIds = if (card.id in selectedCardIds) {
                                                selectedCardIds - card.id
                                            } else if (selectedCardIds.size < 3) {
                                                selectedCardIds + card.id
                                            } else {
                                                selectedCardIds
                                            }
                                        },
                                    )
                                }
                                repeat(3 - rowCards.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                Button(
                    enabled = canTradeSelection,
                    onClick = {
                        onTrade(selectedCards)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Text(if (cards.size >= GameLogic.FORCED_CARD_TRADE_HAND_SIZE) "Trade required" else "Trade")
                }
                Button(
                    enabled = canDismiss,
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    Text("OK")
                }
            }
        }
    }
}

private fun cardAvailabilityMessage(
    cardCount: Int,
    hasValidTrade: Boolean,
    mustTradeCards: Boolean,
): String = when {
    mustTradeCards -> "You have $cardCount cards. Trade cards before continuing."
    hasValidTrade -> "You have $cardCount cards available. A card trade is available."
    cardCount > 0 -> "You have $cardCount cards available."
    else -> "No cards are available."
}

@Composable
private fun cardAvailabilityColor(
    hasValidTrade: Boolean,
    mustTradeCards: Boolean,
): Color = when {
    mustTradeCards -> MaterialTheme.colorScheme.error
    hasValidTrade -> Color(0xFF2E7D32)
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun readableContentColor(background: Color): Color {
    val luminance = (0.299f * background.red) + (0.587f * background.green) + (0.114f * background.blue)
    return if (luminance > 0.55f) Color.Black else Color.White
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
            .aspectRatio(2.5f / 3.5f)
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
                    style = MaterialTheme.typography.titleSmall,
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
                            style = MaterialTheme.typography.bodySmall,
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
                        maxLines = 1,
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

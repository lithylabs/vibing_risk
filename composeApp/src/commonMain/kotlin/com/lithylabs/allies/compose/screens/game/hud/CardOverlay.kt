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
    countries: Map<String, CountryView>,
    mapConfig: MapConfig,
    playerId: String,
    playerColor: Color,
    currentResources: Int,
    troopGain: Int,
    nextTradeBonus: Int,
    phase: TurnPhase,
    inputEnabled: Boolean,
    onDismiss: () -> Unit,
    onTrade: (List<RiskCard>) -> Unit,
) {
    var selectedCardIds by remember(cards) { mutableStateOf(emptySet<String>()) }
    var pendingTradedCardIds by remember { mutableStateOf(emptySet<String>()) }
    var pendingTradeBonus by remember { mutableIntStateOf(0) }
    var pendingNextTradeBonus by remember { mutableStateOf<Int?>(null) }
    val cardIds = remember(cards) { cards.map(RiskCard::id).toSet() }
    LaunchedEffect(cardIds, currentResources, nextTradeBonus) {
        if (pendingTradedCardIds.any { cardId -> cardId !in cardIds }) {
            pendingTradedCardIds = emptySet()
            pendingTradeBonus = 0
            pendingNextTradeBonus = null
        }
    }
    val countriesById = remember(mapConfig) { mapConfig.countries.associateBy(MapCountryConfig::id) }
    val visibleCards = cards.filterNot { card -> card.id in pendingTradedCardIds }
    val selectedCards = visibleCards.filter { card -> card.id in selectedCardIds }
    val canTradeSelection = inputEnabled &&
        phase == TurnPhase.Draft &&
        GameLogic.canTradeCards(selectedCards)
    val mustTradeCards = phase == TurnPhase.Draft &&
        visibleCards.size >= GameLogic.FORCED_CARD_TRADE_HAND_SIZE
    val hasTradeAvailable = GameLogic.firstTradeableSet(visibleCards) != null
    val displayedResources = currentResources + pendingTradeBonus
    val displayedNextTradeBonus = pendingNextTradeBonus ?: nextTradeBonus
    val troopGainBreakdown = remember(countries, mapConfig, playerId, displayedResources, troopGain) {
        TroopGainBreakdown.from(
            countries = countries,
            mapConfig = mapConfig,
            playerId = playerId,
            currentResources = displayedResources,
            troopGain = troopGain,
        )
    }

    Dialog(onDismissRequest = {}) {
        Surface(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 560.dp)
                .heightIn(max = 620.dp),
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
                        style = MaterialTheme.typography.displaySmall,
                        color = readableContentColor(playerColor),
                    )
                }

                TroopGainSection(breakdown = troopGainBreakdown)

                CardTradeHeader(
                    nextTradeBonus = displayedNextTradeBonus,
                    hasTradeAvailable = hasTradeAvailable,
                    canTradeSelection = canTradeSelection,
                    onTrade = {
                        pendingTradedCardIds = pendingTradedCardIds + selectedCardIds
                        pendingTradeBonus += displayedNextTradeBonus
                        pendingNextTradeBonus = GameLogic.nextTradeBonusAfter(displayedNextTradeBonus)
                        onTrade(selectedCards)
                        selectedCardIds = emptySet()
                    },
                )

                if (visibleCards.isEmpty()) {
                    Text(
                        text = "No cards",
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy((-10).dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            visibleCards.forEachIndexed { index, card ->
                                RiskCardTile(
                                    card = card,
                                    country = card.countryId?.let(countriesById::get),
                                    selected = card.id in selectedCardIds,
                                    compact = true,
                                    modifier = Modifier
                                        .width(68.dp)
                                        .height(96.dp)
                                        .zIndex(index.toFloat()),
                                    onClick = {
                                        selectedCardIds = if (card.id in selectedCardIds) {
                                            selectedCardIds - card.id
                                        } else if (canSelectCardForTrade(selectedCards, card)) {
                                            selectedCardIds + card.id
                                        } else {
                                            selectedCardIds
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                Button(
                    enabled = !mustTradeCards,
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    Text(
                        when {
                            mustTradeCards -> "Trade Required"
                            else -> "Start Draft"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CardTradeHeader(
    nextTradeBonus: Int,
    hasTradeAvailable: Boolean,
    canTradeSelection: Boolean,
    onTrade: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Next Trade: $nextTradeBonus",
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (hasTradeAvailable) {
            Button(
                enabled = canTradeSelection,
                onClick = onTrade,
                modifier = Modifier.height(34.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            ) {
                Text(if (canTradeSelection) "Trade" else "Trade Available")
            }
        }
    }
}

private fun canSelectCardForTrade(
    selectedCards: List<RiskCard>,
    candidate: RiskCard,
): Boolean = when {
    candidate in selectedCards -> true
    selectedCards.size < 2 -> true
    selectedCards.size == 2 -> GameLogic.canTradeCards(selectedCards + candidate)
    else -> false
}

@Composable
private fun TroopGainSection(
    breakdown: TroopGainBreakdown,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Gained Troops",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = breakdown.total.toString(),
                style = MaterialTheme.typography.displayMedium,
                maxLines = 1,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BreakdownLine(
                label = "Countries ${breakdown.countryCount} / 3",
                value = breakdown.countryTroops,
            )
            if (breakdown.continentBonuses.isNotEmpty()) {
                Text(
                    text = "Continents",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                breakdown.continentBonuses.forEach { continent ->
                    BreakdownLine(label = continent.name, value = continent.troops)
                }
            }
            BreakdownLine(label = "Cards", value = breakdown.cardTroops)
        }
    }
}

@Composable
private fun BreakdownLine(
    label: String,
    value: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "= $value",
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

private data class TroopGainBreakdown(
    val total: Int,
    val countryCount: Int,
    val countryTroops: Int,
    val continentBonuses: List<ContinentTroopBonus>,
    val cardTroops: Int,
) {
    companion object {
        fun from(
            countries: Map<String, CountryView>,
            mapConfig: MapConfig,
            playerId: String,
            currentResources: Int,
            troopGain: Int,
        ): TroopGainBreakdown {
            val countryCount = countries.values.count { country -> country.ownerId == playerId }
            val countryTroops = maxOf(GameLogic.DEFAULT_RESOURCE_GAIN, countryCount / 3)
            val continentBonuses = mapConfig.continents
                .filter { continent ->
                    continent.countryIds.isNotEmpty() &&
                        continent.countryIds.all { countryId -> countries[countryId]?.ownerId == playerId }
                }
                .map { continent -> ContinentTroopBonus(continent.name, continent.troopBonus) }
            val mapTroops = countryTroops + continentBonuses.sumOf(ContinentTroopBonus::troops)
            val cardTroops = (currentResources - mapTroops).coerceAtLeast(0)
            return TroopGainBreakdown(
                total = maxOf(currentResources, troopGain),
                countryCount = countryCount,
                countryTroops = countryTroops,
                continentBonuses = continentBonuses,
                cardTroops = cardTroops,
            )
        }
    }
}

private data class ContinentTroopBonus(
    val name: String,
    val troops: Int,
)

private fun readableContentColor(background: Color): Color {
    val luminance = (0.299f * background.red) + (0.587f * background.green) + (0.114f * background.blue)
    return if (luminance > 0.55f) Color.Black else Color.White
}

@Suppress("SameParameterValue")
@Composable
private fun RiskCardTile(
    card: RiskCard,
    country: MapCountryConfig?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = modifier
            .then(if (compact) Modifier else Modifier.aspectRatio(2.5f / 3.5f))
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
                    style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.titleSmall,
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

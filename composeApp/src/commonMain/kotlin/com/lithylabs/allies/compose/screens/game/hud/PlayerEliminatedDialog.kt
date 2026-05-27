package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*

@Composable
internal fun KillDialog(
    eliminatedPlayerName: String,
    gainedCards: List<RiskCard>,
    mapConfig: MapConfig,
    playerColor: Color,
    onDismiss: () -> Unit,
) {
    val countriesById = remember(mapConfig) { mapConfig.countries.associateBy(MapCountryConfig::id) }
    Dialog(onDismissRequest = {}) {
        Surface(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 520.dp)
                .heightIn(max = 420.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = MaterialTheme.shapes.medium,
            tonalElevation = 6.dp,
        ) {
            Column(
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
                        text = "$eliminatedPlayerName got Eliminated",
                        style = MaterialTheme.typography.headlineSmall,
                        color = readableContentColor(playerColor),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = if (gainedCards.isEmpty()) "No cards gained." else "Cards gained",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )

                RiskCardRow(
                    cards = gainedCards,
                    countriesById = countriesById,
                    selectedCardIds = emptySet(),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    onCardClick = {},
                )

                Button(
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

@Composable
internal fun KillTradeDialog(
    cards: List<RiskCard>,
    mapConfig: MapConfig,
    playerColor: Color,
    nextTradeBonus: Int,
    phase: TurnPhase,
    inputEnabled: Boolean,
    onDismiss: () -> Unit,
    onTrade: (List<RiskCard>) -> Unit,
) {
    var selectedCardIds by remember(cards) { mutableStateOf(emptySet<String>()) }
    var pendingTradedCardIds by remember { mutableStateOf(emptySet<String>()) }
    var pendingNextTradeBonus by remember { mutableStateOf<Int?>(null) }
    val cardIds = remember(cards) { cards.map(RiskCard::id).toSet() }
    LaunchedEffect(cardIds, nextTradeBonus) {
        if (pendingTradedCardIds.any { cardId -> cardId !in cardIds }) {
            pendingTradedCardIds = emptySet()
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
    val tradeableSets = remember(visibleCards) { tradeableCardSets(visibleCards) }
    val hasTradeAvailable = tradeableSets.isNotEmpty()
    val hasSelectedCards = selectedCardIds.isNotEmpty()
    val displayedNextTradeBonus = pendingNextTradeBonus ?: nextTradeBonus

    Dialog(onDismissRequest = {}) {
        Surface(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 560.dp)
                .heightIn(max = 460.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = MaterialTheme.shapes.medium,
            tonalElevation = 6.dp,
        ) {
            Column(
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
                        text = "Trade Cards",
                        style = MaterialTheme.typography.headlineSmall,
                        color = readableContentColor(playerColor),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                CardTradeHeader(
                    nextTradeBonus = displayedNextTradeBonus,
                    hasTradeAvailable = hasTradeAvailable,
                    canTradeSelection = inputEnabled && phase == TurnPhase.Draft && hasTradeAvailable,
                    tradeButtonLabel = "Select Trade",
                    tradeButtonGreen = true,
                    onTrade = {
                        selectedCardIds = nextTradeSelection(
                            tradeableSets = tradeableSets,
                            selectedCardIds = selectedCardIds,
                        )
                    },
                )

                RiskCardRow(
                    cards = visibleCards,
                    countriesById = countriesById,
                    selectedCardIds = selectedCardIds,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    onCardClick = { card ->
                        selectedCardIds = if (card.id in selectedCardIds) {
                            selectedCardIds - card.id
                        } else if (canSelectCardForTrade(selectedCards, card)) {
                            selectedCardIds + card.id
                        } else {
                            selectedCardIds
                        }
                    },
                )

                Button(
                    enabled = !mustTradeCards || hasSelectedCards,
                    onClick = {
                        when {
                            canTradeSelection -> {
                                pendingTradedCardIds = pendingTradedCardIds + selectedCardIds
                                pendingNextTradeBonus = GameLogic.nextTradeBonusAfter(displayedNextTradeBonus)
                                onTrade(selectedCards)
                                selectedCardIds = emptySet()
                            }
                            hasSelectedCards -> selectedCardIds = emptySet()
                            else -> onDismiss()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    Text(
                        when {
                            canTradeSelection -> "Trade"
                            hasSelectedCards -> "Cancel Trade"
                            mustTradeCards -> "Trade Required"
                            else -> "Start Draft"
                        }
                    )
                }
            }
        }
    }
}

private fun nextTradeSelection(
    tradeableSets: List<List<RiskCard>>,
    selectedCardIds: Set<String>,
): Set<String> {
    if (tradeableSets.isEmpty()) {
        return selectedCardIds
    }
    val tradeableSetIds = tradeableSets.map { set -> set.mapTo(mutableSetOf(), RiskCard::id) }
    val selectedTradeIndex = tradeableSetIds.indexOf(selectedCardIds)
    return tradeableSetIds[(selectedTradeIndex + 1).floorMod(tradeableSetIds.size)]
}

private fun Int.floorMod(divisor: Int): Int =
    ((this % divisor) + divisor) % divisor

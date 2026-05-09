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
internal fun CardsDialog(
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
    val hasTradeAvailable = GameLogic.firstTradeableSet(visibleCards) != null
    val displayedNextTradeBonus = pendingNextTradeBonus ?: nextTradeBonus

    Dialog(onDismissRequest = { if (!mustTradeCards) onDismiss() }) {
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
                        text = "Cards",
                        style = MaterialTheme.typography.headlineSmall,
                        color = readableContentColor(playerColor),
                        maxLines = 1,
                    )
                }

                CardTradeHeader(
                    nextTradeBonus = displayedNextTradeBonus,
                    hasTradeAvailable = hasTradeAvailable,
                    canTradeSelection = canTradeSelection,
                    onTrade = {
                        pendingTradedCardIds = pendingTradedCardIds + selectedCardIds
                        pendingNextTradeBonus = GameLogic.nextTradeBonusAfter(displayedNextTradeBonus)
                        onTrade(selectedCards)
                        selectedCardIds = emptySet()
                    },
                )

                Text(
                    text = cardTradeStatus(
                        cardCount = visibleCards.size,
                        hasTradeAvailable = hasTradeAvailable,
                        canTradeSelection = canTradeSelection,
                        mustTradeCards = mustTradeCards,
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        mustTradeCards -> MaterialTheme.colorScheme.error
                        hasTradeAvailable -> Color(0xFF2E7D32)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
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
                    enabled = !mustTradeCards,
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    Text(if (mustTradeCards) "Trade Required" else "Close")
                }
            }
        }
    }
}

private fun cardTradeStatus(
    cardCount: Int,
    hasTradeAvailable: Boolean,
    canTradeSelection: Boolean,
    mustTradeCards: Boolean,
): String = when {
    canTradeSelection -> "Trade selected cards for troops."
    mustTradeCards -> "Trade required before continuing."
    hasTradeAvailable -> "Trade available. Select 3 matching cards."
    cardCount > 0 -> "No trade available."
    else -> "No cards."
}

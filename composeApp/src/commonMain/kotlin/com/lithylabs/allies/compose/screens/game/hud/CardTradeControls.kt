package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*

@Composable
internal fun CardTradeHeader(
    nextTradeBonus: Int,
    hasTradeAvailable: Boolean,
    canTradeSelection: Boolean,
    modifier: Modifier = Modifier,
    tradeButtonLabel: String = if (canTradeSelection) "Trade" else "Trade Available",
    tradeButtonGreen: Boolean = false,
    onTrade: () -> Unit,
) {
    Row(
        modifier = modifier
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
            val colors = if (tradeButtonGreen) {
                ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2E7D32),
                    contentColor = Color.White,
                )
            } else {
                ButtonDefaults.buttonColors()
            }
            Button(
                enabled = canTradeSelection,
                onClick = onTrade,
                colors = colors,
                modifier = Modifier.height(34.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            ) {
                Text(tradeButtonLabel)
            }
        }
    }
}

internal fun canSelectCardForTrade(
    selectedCards: List<RiskCard>,
    candidate: RiskCard,
): Boolean = when {
    candidate in selectedCards -> true
    selectedCards.size < 2 -> true
    selectedCards.size == 2 -> GameLogic.canTradeCards(selectedCards + candidate)
    else -> false
}

internal fun tradeableCardSets(cards: List<RiskCard>): List<List<RiskCard>> =
    buildList {
        for (firstIndex in 0 until cards.size - 2) {
            for (secondIndex in firstIndex + 1 until cards.size - 1) {
                for (thirdIndex in secondIndex + 1 until cards.size) {
                    val set = listOf(cards[firstIndex], cards[secondIndex], cards[thirdIndex])
                    if (GameLogic.canTradeCards(set)) {
                        add(set)
                    }
                }
            }
        }
    }

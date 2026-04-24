package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*

@Composable
internal fun CardOverlay(
    cards: List<RiskCard>,
    nextTradeBonus: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onTrade: (List<RiskCard>) -> Unit,
) {
    val tradeableSet = GameLogic.firstTradeableSet(cards)
    Surface(
        modifier = modifier
            .padding(12.dp)
            .widthIn(min = 220.dp, max = 320.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Cards ${cards.size}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "+$nextTradeBonus troops",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                text = cards.joinToString(separator = " ") { it.symbol.shortLabel() }.ifBlank { "No cards" },
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                enabled = enabled && tradeableSet != null,
                onClick = { tradeableSet?.let(onTrade) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (cards.size >= GameLogic.FORCED_CARD_TRADE_HAND_SIZE) "Trade required" else "Trade set")
            }
        }
    }
}

private fun RiskCardSymbol.shortLabel(): String = when (this) {
    RiskCardSymbol.Infantry -> "I"
    RiskCardSymbol.Cavalry -> "C"
    RiskCardSymbol.Artillery -> "A"
    RiskCardSymbol.Wild -> "W"
}

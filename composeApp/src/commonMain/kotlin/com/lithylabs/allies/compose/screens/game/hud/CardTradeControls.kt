package com.lithylabs.allies.compose.screens.game.hud

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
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

internal fun canSelectCardForTrade(
    selectedCards: List<RiskCard>,
    candidate: RiskCard,
): Boolean = when {
    candidate in selectedCards -> true
    selectedCards.size < 2 -> true
    selectedCards.size == 2 -> GameLogic.canTradeCards(selectedCards + candidate)
    else -> false
}

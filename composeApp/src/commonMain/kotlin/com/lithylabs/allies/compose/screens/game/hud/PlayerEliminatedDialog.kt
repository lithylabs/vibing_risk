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
internal fun PlayerEliminatedDialog(
    eliminatedPlayerName: String,
    attackCountryName: String,
    conqueredCountryName: String,
    movableTroops: Int,
    gainedCards: List<RiskCard>,
    ownedCards: List<RiskCard>,
    mapConfig: MapConfig,
    playerColor: Color,
    troopSlider: ClientTroopSlider?,
    nextTradeBonus: Int,
    phase: TurnPhase,
    inputEnabled: Boolean,
    onDismiss: () -> Unit,
    onTroopSliderChange: (Int) -> Unit,
    onSubmitAttackMove: () -> Unit,
    onTrade: (List<RiskCard>) -> Unit,
) {
    var selectedCardIds by remember(gainedCards, ownedCards) { mutableStateOf(emptySet<String>()) }
    var pendingTradedCardIds by remember { mutableStateOf(emptySet<String>()) }
    var pendingNextTradeBonus by remember { mutableStateOf<Int?>(null) }
    val allCardIds = remember(gainedCards, ownedCards) {
        (gainedCards + ownedCards).map(RiskCard::id).toSet()
    }
    LaunchedEffect(allCardIds, nextTradeBonus) {
        if (pendingTradedCardIds.any { cardId -> cardId !in allCardIds }) {
            pendingTradedCardIds = emptySet()
            pendingNextTradeBonus = null
        }
    }

    val countriesById = remember(mapConfig) { mapConfig.countries.associateBy(MapCountryConfig::id) }
    val visibleGainedCards = gainedCards.filterNot { card -> card.id in pendingTradedCardIds }
    val visibleOwnedCards = ownedCards.filterNot { card -> card.id in pendingTradedCardIds }
    val visibleCards = visibleGainedCards + visibleOwnedCards
    val selectedCards = visibleCards.filter { card -> card.id in selectedCardIds }
    val canTradeSelection = inputEnabled &&
        phase == TurnPhase.Draft &&
        GameLogic.canTradeCards(selectedCards)
    val mustTradeCards = phase == TurnPhase.Draft &&
        visibleCards.size >= GameLogic.FORCED_CARD_TRADE_HAND_SIZE
    val hasTradeAvailable = GameLogic.firstTradeableSet(visibleCards) != null
    val displayedNextTradeBonus = pendingNextTradeBonus ?: nextTradeBonus

    Dialog(onDismissRequest = {}) {
        Surface(
            modifier = Modifier
                .widthIn(min = 340.dp, max = 620.dp)
                .heightIn(max = 700.dp),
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

                troopSlider?.let { slider ->
                    AttackMoveSection(
                        attackCountryName = attackCountryName,
                        conqueredCountryName = conqueredCountryName,
                        movableTroops = movableTroops,
                        troopSlider = slider,
                        onTroopSliderChange = onTroopSliderChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    )
                }

                HorizontalDivider()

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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CardSection(
                        title = "Gained",
                        cards = visibleGainedCards,
                        countriesById = countriesById,
                        selectedCardIds = selectedCardIds,
                        modifier = Modifier.weight(1f),
                        onCardClick = { card ->
                            selectedCardIds = nextSelectedCardIds(selectedCards, selectedCardIds, card)
                        },
                    )
                    CardSection(
                        title = "Owned",
                        cards = visibleOwnedCards,
                        countriesById = countriesById,
                        selectedCardIds = selectedCardIds,
                        modifier = Modifier.weight(1f),
                        onCardClick = { card ->
                            selectedCardIds = nextSelectedCardIds(selectedCards, selectedCardIds, card)
                        },
                    )
                }

                Button(
                    enabled = troopSlider != null || !mustTradeCards,
                    onClick = {
                        if (troopSlider != null) {
                            onSubmitAttackMove()
                            if (mustTradeCards) {
                                return@Button
                            }
                        }
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    Text(
                        when {
                            mustTradeCards -> "Trade Required"
                            troopSlider != null -> "Move Troops"
                            phase == TurnPhase.Draft -> "Start Draft"
                            else -> "Continue"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AttackMoveSection(
    attackCountryName: String,
    conqueredCountryName: String,
    movableTroops: Int,
    troopSlider: ClientTroopSlider,
    modifier: Modifier = Modifier,
    onTroopSliderChange: (Int) -> Unit,
) {
    val movedTroops = troopSlider.value.coerceIn(troopSlider.min, troopSlider.max)
    val remainingTroops = (movableTroops - movedTroops).coerceAtLeast(1)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TroopMoveCountBox(
                label = attackCountryName,
                value = remainingTroops,
                modifier = Modifier.weight(1f),
            )
            TroopMoveCountBox(
                label = conqueredCountryName,
                value = movedTroops,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = "Pick troops to move",
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        CompactTroopSlider(
            state = troopSlider,
            onValueChange = onTroopSliderChange,
        )
    }
}

@Composable
private fun TroopMoveCountBox(
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.height(78.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = MaterialTheme.shapes.small,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CardSection(
    title: String,
    cards: List<RiskCard>,
    countriesById: Map<String, MapCountryConfig>,
    selectedCardIds: Set<String>,
    modifier: Modifier = Modifier,
    onCardClick: (RiskCard) -> Unit,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        RiskCardRow(
            cards = cards,
            countriesById = countriesById,
            selectedCardIds = selectedCardIds,
            cardWidth = 58.dp,
            cardHeight = 82.dp,
            overlap = 14.dp,
            onCardClick = onCardClick,
        )
    }
}

private fun nextSelectedCardIds(
    selectedCards: List<RiskCard>,
    selectedCardIds: Set<String>,
    card: RiskCard,
): Set<String> = when {
    card.id in selectedCardIds -> selectedCardIds - card.id
    canSelectCardForTrade(selectedCards, card) -> selectedCardIds + card.id
    else -> selectedCardIds
}

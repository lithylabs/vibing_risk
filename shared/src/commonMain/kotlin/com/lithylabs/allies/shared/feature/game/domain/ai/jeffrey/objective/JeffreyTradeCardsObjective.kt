package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.objective

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import kotlin.random.*

class JeffreyTradeCardsObjective(
    cardIds: List<String>,
    private val noTradeReason: String? = null,
) : AiObjective<JeffreyAiSession> {
    private val initialCardIds: List<String> = cardIds
    override val goal: AiGoal<JeffreyAiSession> = JeffreyTradeCardsGoal
    override var status: AiObjectiveStatus = AiObjectiveStatus.Active
    override var statusReason: String? = if (initialCardIds.size == 3) null else noTradeReason
    private var traded = false

    override fun commentReason(session: JeffreyAiSession): String =
        if (canTrade(session)) "tradeable set available" else noTradeReason.orEmpty()

    override fun commentDecision(session: JeffreyAiSession): String? =
        currentCardIds(session).takeIf { ids -> ids.isNotEmpty() }?.joinToString(",")

    override fun processLastMove(
        session: JeffreyAiSession,
        lastAction: GameAction?,
        objectives: List<AiObjective<JeffreyAiSession>>,
    ): AiObjectiveStatus =
        when {
            traded -> AiObjectiveStatus.Success
            lastAction is GameAction.TradeCards && lastAction.playerId == session.memory.playerId -> {
                traded = true
                session.context.tradeableCardIds.removeAll(lastAction.cardIds.toSet())
                session.context.cardResourceGain = 0
                statusReason = "traded selected card set"
                AiObjectiveStatus.Success
            }
            canTrade(session) -> AiObjectiveStatus.Active
            session.context.phase == TurnPhase.Draft -> {
                statusReason = noTradeReason
                AiObjectiveStatus.NoAction
            }
            else -> AiObjectiveStatus.NoAction
        }

    override fun createDraftAction(
        session: JeffreyAiSession,
        random: Random,
    ): GameAction? {
        val cardIds = currentCardIds(session)
        return if (canTrade(session)) GameAction.TradeCards(
            actionIndex = session.context.nextActionIndex,
            cardIds = cardIds,
            playerId = session.memory.playerId,
        ) else null
    }

    private fun canTrade(session: JeffreyAiSession): Boolean =
        !traded &&
            session.context.phase == TurnPhase.Draft &&
            currentCardIds(session).size == 3 &&
            session.context.tradeableCardIds.containsAll(currentCardIds(session))

    private fun currentCardIds(session: JeffreyAiSession): List<String> =
        session.context.tradeableCardIds.takeIf { cardIds -> cardIds.size == 3 }
            ?.toList()
            ?: initialCardIds
}

package com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.*
import com.lithylabs.allies.shared.feature.game.domain.state.*

class JeffreyAiSession(
    override val memory: JeffreyMemory,
    var context: JeffreyAiContext,
) : AiSession {
    override fun endPhaseAction(): GameAction =
        when (context.phase) {
            TurnPhase.Draft -> GameAction.EndDraft(context.nextActionIndex, memory.playerId)
            TurnPhase.Attack -> GameAction.EndAttack(context.nextActionIndex, memory.playerId)
            TurnPhase.Fortify -> GameAction.EndTurn(context.nextActionIndex, memory.playerId)
        }
}

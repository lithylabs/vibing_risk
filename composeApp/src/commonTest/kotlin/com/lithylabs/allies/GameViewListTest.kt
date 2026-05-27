package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.test.*

class GameViewListTest {
    @Test
    fun `optimistic append requires next action index`() {
        val viewList = GameViewList(updateOf(step(0)))

        val error = assertFailsWith<IllegalStateException> {
            viewList.appendOptimisticView(step(2))
        }

        assertEquals("Expected optimistic action index 1 but got 2", error.message)
    }

    @Test
    fun `authoritative reconcile advances optimistic marker without replacing matching steps`() {
        val optimisticStep = step(1)
        val viewList = GameViewList(updateOf(step(0)))
        viewList.appendOptimisticView(optimisticStep)

        val changed = viewList.reconcileAuthoritative(updateOf(optimisticStep))

        assertTrue(changed)
        assertNull(viewList.optimisticFromActionIndex)
        assertEquals(listOf(step(0).action, optimisticStep.action), viewList.actions)
        assertEquals(optimisticStep.view, viewList.authoritativeGameView)
        assertEquals(optimisticStep.view, viewList.getGameView(1))
    }

    @Test
    fun `authoritative reconcile ignores older ping update while optimistic action is pending`() {
        val initialStep = step(0)
        val optimisticStep = step(1, resources = 1)
        val viewList = GameViewList(updateOf(initialStep))
        viewList.appendOptimisticView(optimisticStep)

        val staleChanged = viewList.reconcileAuthoritative(updateOf(initialStep))

        assertFalse(staleChanged)
        assertEquals(1, viewList.optimisticFromActionIndex)
        assertEquals(optimisticStep.view, viewList.authoritativeGameView)

        val acceptedChanged = viewList.reconcileAuthoritative(updateOf(optimisticStep))

        assertTrue(acceptedChanged)
        assertNull(viewList.optimisticFromActionIndex)
        assertEquals(optimisticStep.view, viewList.authoritativeGameView)
    }

    @Test
    fun `authoritative reconcile only checks action mismatch for existing action`() {
        val viewList = GameViewList(updateOf(step(0)))
        viewList.appendOptimisticView(step(1, resources = 1))

        val changed = viewList.reconcileAuthoritative(updateOf(step(1, resources = 2)))

        assertTrue(changed)
        assertNull(viewList.optimisticFromActionIndex)
        assertEquals(step(1, resources = 1).view, viewList.authoritativeGameView)
    }

    @Test
    fun `authoritative reconcile throws on action mismatch`() {
        val viewList = GameViewList(updateOf(step(0)))
        viewList.appendOptimisticView(step(1))

        val error = assertFailsWith<IllegalStateException> {
            viewList.reconcileAuthoritative(
                updateOf(
                    step(
                        actionIndex = 1,
                        action = GameAction.EndDraft(actionIndex = 1),
                    )
                )
            )
        }

        assertEquals("Authoritative action 1 differs from local action", error.message)
    }

    @Test
    fun `reset replaces from first passed action index`() {
        val viewList = GameViewList(updateOf(step(0), step(1), step(2)))

        viewList.reset(updateOf(step(1, resources = 5)))

        assertEquals(listOf(step(0).action, step(1, resources = 5).action), viewList.actions)
        assertEquals(step(1, resources = 5).view, viewList.authoritativeGameView)
        assertEquals(step(1, resources = 5).view, viewList.getGameView(1))
        assertNull(viewList.optimisticFromActionIndex)
    }

    @Test
    fun `actions reference stays stable and follows step updates`() {
        val viewList = GameViewList(updateOf(step(0)))
        val actions = viewList.actions

        viewList.appendOptimisticView(step(1))
        viewList.reset(updateOf(step(1, resources = 5)))

        assertSame(actions, viewList.actions)
        assertEquals(listOf(0, 1), actions.map(GameAction::actionIndex))
    }

    private fun step(
        actionIndex: Int,
        resources: Int = 0,
        action: GameAction = GameAction.StartGame(actionIndex = actionIndex),
    ): GameViewStep =
        GameViewStep(
            action = action,
            view = GameView(
                players = listOf(PlayerView(id = "0", colorPaletteIndex = 0, controller = PlayerController.Human, cardCount = 0)),
                map = mapOf("a" to CountryView(ownerId = "0", troopCount = 1)),
                turnIndex = 0,
                roundNumber = 1,
                currentPlayerId = "0",
                phase = TurnPhase.Draft,
                resources = resources,
                resourceGain = 0,
                nextActionIndex = actionIndex + 1,
            ),
        )

    private fun updateOf(vararg steps: GameViewStep): PlayerGameUpdate =
        PlayerGameUpdate(
            playerId = "0",
            latestGameView = steps.last().view,
            actions = steps.map(GameViewStep::action),
        )
}

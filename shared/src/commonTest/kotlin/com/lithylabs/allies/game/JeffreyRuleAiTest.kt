package com.lithylabs.allies.game

import com.lithylabs.allies.*
import com.lithylabs.allies.shared.feature.game.domain.ai.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.logic.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.cards.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.random.*
import kotlin.test.*

class JeffreyRuleAiTest {
    @Test
    fun `seed records last known action index from action history`() {
        val lastAction = GameAction.EndDraft(actionIndex = 1, playerId = "0")
        val ai = JeffreyRuleAi(
            mapConfig = testMapConfig(),
            session = testJeffreySession(playerId = "0"),
        )
        ai.seedForTest(
            gameState = testGameState(
                actions = listOf(GameAction.EndDraft(actionIndex = 0)),
                startingResources = 0,
            ),
            lastAction = lastAction,
            actionHistory = listOf(
                GameAction.StartGame(actionIndex = 0, playerId = "0"),
                lastAction,
            ),
        )

        assertEquals(1, ai.currentMemory.lastKnownActionIndex)
    }

    @Test
    fun `first step randomly drafts to an owned country when draft troops remain`() {
        val draftState = testGameState(startingResources = 2)
        val ai = JeffreyRuleAi(
            mapConfig = testMapConfig(),
            session = testJeffreySession(playerId = "0"),
            random = Random(1),
        )
        ai.seedForTest(
            gameState = draftState,
            lastAction = GameAction.StartGame(actionIndex = 0, playerId = "0"),
        )

        val action = ai.firstStep()

        assertTrue(action is GameAction.AdjustDraftTroops)
        assertEquals(0, action.actionIndex)
        assertEquals(1, action.numberTroops)
        assertTrue(action.country in listOf("a", "c"))
    }

    @Test
    fun `without selectable objectives first and next step advance draft attack and fortify phases`() {
        val draftState = testGameState(
            startingResources = 0,
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 1),
                "b" to CountryState(ownerId = "1", troopCount = 1),
                "c" to CountryState(ownerId = "0", troopCount = 1),
            ),
        )
        val ai = JeffreyRuleAi(
            mapConfig = testMapConfig(),
            session = testJeffreySession(playerId = "0"),
        )
        ai.seedForTest(
            gameState = draftState,
            lastAction = GameAction.StartGame(actionIndex = 0, playerId = "0"),
        )

        assertEquals(
            GameAction.EndDraft(actionIndex = 0),
            ai.firstStep(),
        )

        val attackState = endDraft(draftState)
        assertEquals(
            GameAction.EndAttack(actionIndex = 1),
            ai.nextAction(
                gameState = attackState,
                lastAction = GameAction.EndDraft(actionIndex = 0, playerId = "0"),
            ),
        )

        val fortifyState = endAttack(attackState)
        assertEquals(
            GameAction.EndTurn(actionIndex = 2),
            ai.nextAction(
                gameState = fortifyState,
                lastAction = GameAction.EndAttack(actionIndex = 1, playerId = "0"),
            ),
        )
    }

    @Test
    fun `next step randomly attacks when attack phase has legal attacks`() {
        val draftState = testGameState(startingResources = 0)
        val attackState = endDraft(draftState)
        val ai = JeffreyRuleAi(
            mapConfig = testMapConfig(),
            session = testJeffreySession(playerId = "0"),
            random = Random(1),
        )
        ai.seedForTest(
            gameState = attackState,
            lastAction = GameAction.EndDraft(actionIndex = 0, playerId = "0"),
        )

        val action = ai.firstStep()

        assertTrue(action is GameAction.AttackCountry)
        assertEquals(1, action.actionIndex)
        assertEquals("a", action.attackerCountry)
        assertEquals("b", action.defenderCountry)
    }
}

class JeffreyGoalAnalyzerTest {
    @Test
    fun `determines legal attacks from owned countries with more than one troop`() {
        val analyzer = JeffreyLegalAttackGoalAnalyzer
        val session = testJeffreySession(playerId = "0")
        val gameState = testGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 3),
                "b" to CountryState(ownerId = "1", troopCount = 1),
                "c" to CountryState(ownerId = "0", troopCount = 1),
            ),
        )

        analyzer.analyze(
            session = session,
            step = GameStep(
                action = GameAction.StartGame(actionIndex = 0, playerId = "0"),
                gameState = gameState,
            ),
            mapConfig = testMapConfig(),
        )

        assertEquals(
            listOf(
                AiLegalAttack(
                    attackerCountry = "a",
                    defenderCountry = "b",
                    attackerTroops = 3,
                    defenderTroops = 1,
                    defenderPlayerId = "1",
                )
            ),
            session.context.legalAttacks,
        )
    }

    @Test
    fun `includes multiple legal enemy borders and excludes owned neighbors`() {
        val analyzer = JeffreyLegalAttackGoalAnalyzer
        val session = testJeffreySession(playerId = "0")
        val mapConfig = MapConfig(
            width = 100.0,
            height = 100.0,
            countries = listOf(
                MapCountryConfig(id = "a", name = "A", path = "", connectedCountries = listOf("b", "c", "d")),
                MapCountryConfig(id = "b", name = "B", path = "", connectedCountries = listOf("a")),
                MapCountryConfig(id = "c", name = "C", path = "", connectedCountries = listOf("a")),
                MapCountryConfig(id = "d", name = "D", path = "", connectedCountries = listOf("a")),
            ),
        )
        val gameState = testGameState(
            countries = linkedMapOf(
                "a" to CountryState(ownerId = "0", troopCount = 5),
                "b" to CountryState(ownerId = "1", troopCount = 2),
                "c" to CountryState(ownerId = "2", troopCount = 3),
                "d" to CountryState(ownerId = "0", troopCount = 4),
            ),
        )

        analyzer.analyze(
            session = session,
            step = GameStep(
                action = GameAction.StartGame(actionIndex = 0, playerId = "0"),
                gameState = gameState,
            ),
            mapConfig = mapConfig,
        )

        assertEquals(
            listOf(
                AiLegalAttack("a", "b", attackerTroops = 5, defenderTroops = 2, defenderPlayerId = "1"),
                AiLegalAttack("a", "c", attackerTroops = 5, defenderTroops = 3, defenderPlayerId = "2"),
            ),
            session.context.legalAttacks,
        )
    }

    @Test
    fun `includes draft facts for owned countries and remaining draft troops`() {
        val analyzer = JeffreyBasicAnalyzer
        val session = testJeffreySession(playerId = "0")
        val gameState = testGameState(startingResources = 3)
            .copy(
                nextCardTradeBonus = 6,
                players = listOf(
                    PlayerState(
                        id = "0",
                        colorPaletteIndex = 0,
                        cards = listOf(
                            RiskCard(id = "i", symbol = RiskCardSymbol.Infantry),
                            RiskCard(id = "c", symbol = RiskCardSymbol.Cavalry),
                            RiskCard(id = "a", symbol = RiskCardSymbol.Artillery),
                        ),
                    ),
                    PlayerState(id = "1", colorPaletteIndex = 1),
                )
            )

        analyzer.analyze(
            session = session,
            step = GameStep(
                action = GameAction.StartGame(actionIndex = 0, playerId = "0"),
                gameState = gameState,
            ),
            mapConfig = testMapConfig(),
        )

        assertEquals(3, session.context.draftTroopsRemaining)
        assertEquals(6, session.context.cardResourceGain)
        assertEquals(
            mapOf(
                "0" to mutableListOf("a", "c"),
                "1" to mutableListOf("b"),
            ),
            session.context.ownedCountriesByPlayer,
        )
    }
}

private fun testJeffreySession(
    playerId: String,
    lastKnownActionIndex: Int = 0,
): JeffreyAiSession =
    JeffreyAiSession(
        memory = JeffreyMemory(
            lastKnownActionIndex = lastKnownActionIndex,
            playerId = playerId,
        ),
        context = JeffreyAiContext(
            phase = TurnPhase.Draft,
            nextActionIndex = lastKnownActionIndex,
        ),
    )

private fun JeffreyRuleAi.seedForTest(
    gameState: GameState,
    lastAction: GameAction,
    actionHistory: List<GameAction> = listOf(lastAction),
) {
    seed(
        AiSeed(
            gameState = gameState,
            lastAction = lastAction,
            memory = null,
            actionHistory = actionHistory,
        )
    )
}

private fun endDraft(gameState: GameState): GameState =
    GameLogic.applyAction(
        gameState = gameState,
        mapConfig = DefaultMapConfig.value,
        action = GameAction.EndDraft(gameState.nextActionIndex),
    ).gameState

private fun endAttack(gameState: GameState): GameState =
    GameLogic.applyAction(
        gameState = gameState,
        mapConfig = DefaultMapConfig.value,
        action = GameAction.EndAttack(gameState.nextActionIndex),
    ).gameState

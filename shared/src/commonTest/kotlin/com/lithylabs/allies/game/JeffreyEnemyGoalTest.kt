package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.*
import com.lithylabs.allies.shared.feature.game.domain.ai.jeffrey.goal.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.test.*

class JeffreyEnemyGoalTest {
    @Test
    fun `keeps remembered active enemy after mid game`() {
        val session = enemySession(enemyPlayerId = "1")
        val gameState = enemyGameState(
            countries = linkedMapOf(
                "southA" to CountryState(ownerId = "0", troopCount = 5),
                "southB" to CountryState(ownerId = "0", troopCount = 5),
                "northA" to CountryState(ownerId = "1", troopCount = 2),
                "northB" to CountryState(ownerId = "1", troopCount = 2),
            )
        )

        analyzeEnemy(session, gameState)

        assertEquals("1", session.context.pickedEnemy?.playerId)
        assertEquals("remembered enemy", session.context.pickedEnemy?.reason)
        assertEquals("1", session.memory.enemyPlayerId)
    }

    @Test
    fun `picks player who broke complete continent`() {
        val session = enemySession()
        session.seedActionHistory(
            listOf(
                GameAction.AttackCountry(
                    actionIndex = 3,
                    attackerCountry = "northOut",
                    defenderCountry = "northB",
                    conquered = true,
                    defenderOwnerId = "0",
                    playerId = "1",
                )
            )
        )
        val gameState = enemyGameState(
            countries = linkedMapOf(
                "southA" to CountryState(ownerId = "0", troopCount = 5),
                "southB" to CountryState(ownerId = "0", troopCount = 5),
                "northA" to CountryState(ownerId = "0", troopCount = 5),
                "northB" to CountryState(ownerId = "1", troopCount = 2),
                "northOut" to CountryState(ownerId = "1", troopCount = 3),
            )
        )

        analyzeEnemy(session, gameState)

        assertEquals("1", session.context.pickedEnemy?.playerId)
        assertEquals("broke complete continent", session.context.pickedEnemy?.reason)
        assertEquals("north", session.context.pickedEnemy?.targetContinentId)
        assertEquals("1", session.memory.enemyPlayerId)
    }

    @Test
    fun `picks enemy with breakable continent when enemy cannot counter break`() {
        val session = enemySession()
        val gameState = enemyGameState(
            countries = linkedMapOf(
                "southA" to CountryState(ownerId = "0", troopCount = 9),
                "southB" to CountryState(ownerId = "0", troopCount = 5),
                "middle" to CountryState(ownerId = "2", troopCount = 1),
                "northA" to CountryState(ownerId = "1", troopCount = 3),
                "northB" to CountryState(ownerId = "1", troopCount = 2),
            )
        )

        analyzeEnemy(session, gameState)

        assertEquals("1", session.context.pickedEnemy?.playerId)
        assertEquals("breakable continent without counterattack", session.context.pickedEnemy?.reason)
        assertEquals("north", session.context.pickedEnemy?.targetContinentId)
        assertEquals("southA", session.context.pickedEnemy?.sourceCountryId)
        assertEquals("northB", session.context.pickedEnemy?.targetCountryId)
    }

    @Test
    fun `does not pick breakable continent when enemy can counter break within two countries`() {
        val session = enemySession()
        val gameState = enemyGameState(
            countries = linkedMapOf(
                "southA" to CountryState(ownerId = "0", troopCount = 9),
                "southB" to CountryState(ownerId = "0", troopCount = 5),
                "middle" to CountryState(ownerId = "2", troopCount = 1),
                "northA" to CountryState(ownerId = "1", troopCount = 3),
                "northB" to CountryState(ownerId = "1", troopCount = 27),
            )
        )

        analyzeEnemy(session, gameState)

        assertNull(session.context.pickedEnemy)
        assertNull(session.memory.enemyPlayerId)
    }

    private fun analyzeEnemy(
        session: JeffreyAiSession,
        gameState: GameState,
    ) {
        JeffreyBasicAnalyzer.analyze(
            session = session,
            gameState = gameState,
            action = GameAction.StartGame(0, playerId = "0"),
            mapConfig = enemyMapConfig(),
        )
        JeffreyEnemyGoal.analyze(
            session = session,
            gameState = gameState,
            action = GameAction.StartGame(0, playerId = "0"),
            mapConfig = enemyMapConfig(),
        )
    }

    private fun enemySession(enemyPlayerId: String? = null): JeffreyAiSession =
        JeffreyAiSession(
            memory = JeffreyMemory(
                playerId = "0",
                enemyPlayerId = enemyPlayerId,
            ),
            context = JeffreyAiContext(
                phase = TurnPhase.Draft,
                nextActionIndex = 1,
            ),
        )

    private fun enemyGameState(
        countries: Map<String, CountryState>,
    ): GameState =
        GameState(
            players = listOf(
                PlayerState(id = "0", colorPaletteIndex = 0),
                PlayerState(id = "1", colorPaletteIndex = 1),
                PlayerState(id = "2", colorPaletteIndex = 2),
            ),
            map = countries,
            turnIndex = 0,
            roundNumber = 1,
            currentPlayerId = "0",
            phase = TurnPhase.Draft,
            playerResources = 0,
            playerResourceGain = 3,
        )

    private fun enemyMapConfig(): MapConfig =
        MapConfig(
            width = 100.0,
            height = 100.0,
            countries = listOf(
                MapCountryConfig(id = "southA", name = "South A", path = "", connectedCountries = listOf("southB", "middle")),
                MapCountryConfig(id = "southB", name = "South B", path = "", connectedCountries = listOf("southA", "northB")),
                MapCountryConfig(id = "middle", name = "Middle", path = "", connectedCountries = listOf("southA", "northA")),
                MapCountryConfig(id = "northA", name = "North A", path = "", connectedCountries = listOf("middle", "northB")),
                MapCountryConfig(id = "northB", name = "North B", path = "", connectedCountries = listOf("northA", "southB", "northOut")),
                MapCountryConfig(id = "northOut", name = "North Out", path = "", connectedCountries = listOf("northB")),
            ),
            continents = listOf(
                ContinentConfig(
                    id = "south",
                    name = "South",
                    countryIds = listOf("southA", "southB"),
                    troopBonus = 2,
                ),
                ContinentConfig(
                    id = "north",
                    name = "North",
                    countryIds = listOf("northA", "northB"),
                    troopBonus = 2,
                ),
            ),
        )
}

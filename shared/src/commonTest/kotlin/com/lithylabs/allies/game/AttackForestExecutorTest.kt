package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path.*
import com.lithylabs.allies.shared.feature.game.domain.state.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlin.test.*

class AttackForestExecutorTest {
    @Test
    fun `executes smaller sibling branch first`() {
        val forest = AttackForest(
            roots = listOf(
                AttackTarget(
                    countryId = "a",
                    attackCountryId = null,
                    ownerId = "0",
                    troops = 0,
                    cost = 0,
                    targets = listOf(
                        AttackTarget(
                            countryId = "b",
                            attackCountryId = "a",
                            ownerId = "1",
                            troops = 5,
                            cost = 5,
                        ),
                        AttackTarget(
                            countryId = "c",
                            attackCountryId = "a",
                            ownerId = "1",
                            troops = 1,
                            cost = 1,
                        ),
                    ),
                ),
            ),
        )

        assertEquals(
            listOf("c", "b"),
            AttackForestExecutor.executionTargets(forest).map(AttackTarget::countryId),
        )
    }

    @Test
    fun `adjusts excess troops back after completing leaf branch`() {
        val forest = AttackForest(
            roots = listOf(
                AttackTarget(
                    countryId = "a",
                    attackCountryId = null,
                    ownerId = "0",
                    troops = 0,
                    cost = 0,
                    targets = listOf(
                        AttackTarget(
                            countryId = "b",
                            attackCountryId = "a",
                            ownerId = "1",
                            troops = 1,
                            cost = 1,
                        ),
                    ),
                ),
            ),
        )

        val action = AttackForestExecutor.adjustMoveAfterConquer(
            forest = forest,
            lastAction = GameAction.AttackCountry(
                actionIndex = 10,
                attackerCountry = "a",
                defenderCountry = "b",
                conquered = true,
                playerId = "0",
            ),
            countryStates = mapOf(
                "a" to CountryState(ownerId = "0", troopCount = 11),
                "b" to CountryState(ownerId = "0", troopCount = 9),
            ),
            playerId = "0",
            nextActionIndex = 11,
        )

        assertNotNull(action)
        assertEquals("a", action.attackerCountry)
        assertEquals("b", action.defenderCountry)
        assertEquals(15, action.remainingTroops)
        assertEquals(5, action.movedTroops)
    }

    @Test
    fun `does not adjust while captured country has a live child branch`() {
        val forest = AttackForest(
            roots = listOf(
                AttackTarget(
                    countryId = "a",
                    attackCountryId = null,
                    ownerId = "0",
                    troops = 0,
                    cost = 0,
                    targets = listOf(
                        AttackTarget(
                            countryId = "b",
                            attackCountryId = "a",
                            ownerId = "1",
                            troops = 1,
                            cost = 1,
                            targets = listOf(
                                AttackTarget(
                                    countryId = "c",
                                    attackCountryId = "b",
                                    ownerId = "1",
                                    troops = 1,
                                    cost = 1,
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val action = AttackForestExecutor.adjustMoveAfterConquer(
            forest = forest,
            lastAction = GameAction.AttackCountry(
                actionIndex = 10,
                attackerCountry = "a",
                defenderCountry = "b",
                conquered = true,
                playerId = "0",
            ),
            countryStates = mapOf(
                "a" to CountryState(ownerId = "0", troopCount = 11),
                "b" to CountryState(ownerId = "0", troopCount = 9),
                "c" to CountryState(ownerId = "1", troopCount = 1),
            ),
            playerId = "0",
            nextActionIndex = 11,
        )

        assertNull(action)
    }
}

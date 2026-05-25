package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path.*
import kotlin.test.*

class CountryNetworkFinderTest {
    private val finder = CountryNetworkFinder()

    @Test
    fun `finds owned network connected to owned continent seeds`() {
        val network = finder.findContinentNetwork(
            seedCountryIds = setOf("continentA", "enemySeed"),
            ownerId = "0",
            board = board(
                countries = mapOf(
                    "continentA" to country("continentA", "0"),
                    "ownedOutsideA" to country("ownedOutsideA", "0"),
                    "ownedOutsideB" to country("ownedOutsideB", "0"),
                    "enemyBreak" to country("enemyBreak", "1"),
                    "ownedPastEnemy" to country("ownedPastEnemy", "0"),
                    "enemySeed" to country("enemySeed", "1"),
                    "ownedIsland" to country("ownedIsland", "0"),
                ),
                edges = mapOf(
                    "continentA" to setOf("ownedOutsideA"),
                    "ownedOutsideA" to setOf("ownedOutsideB"),
                    "ownedOutsideB" to setOf("enemyBreak"),
                    "enemyBreak" to setOf("ownedPastEnemy"),
                ),
            ),
        )

        assertEquals(
            setOf("continentA", "ownedOutsideA", "ownedOutsideB"),
            network,
        )
    }

    @Test
    fun `returns empty set when no seed is owned by owner`() {
        val network = finder.findContinentNetwork(
            seedCountryIds = setOf("enemySeed"),
            ownerId = "0",
            board = board(
                countries = mapOf(
                    "enemySeed" to country("enemySeed", "1"),
                    "ownedNeighbor" to country("ownedNeighbor", "0"),
                ),
                edges = mapOf(
                    "enemySeed" to setOf("ownedNeighbor"),
                ),
            ),
        )

        assertTrue(network.isEmpty())
    }

    private fun country(
        countryId: String,
        ownerId: String,
    ): AttackCountry =
        AttackCountry(
            countryId = countryId,
            ownerId = ownerId,
            troopCount = 1,
        )

    private fun board(
        countries: Map<String, AttackCountry>,
        edges: Map<String, Set<String>>,
    ): AttackBoard {
        val connectedCountries = countries.keys.associateWith { countryId ->
            val forward = edges[countryId].orEmpty()
            val reverse = edges
                .filterValues { targets -> countryId in targets }
                .keys
            forward + reverse
        }
        return AttackBoard(
            countries = countries,
            connectedCountries = connectedCountries,
        )
    }
}

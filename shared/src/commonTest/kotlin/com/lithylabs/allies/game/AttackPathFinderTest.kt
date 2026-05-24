package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path.*
import kotlin.test.*

class AttackPathFinderTest {
    private val finder = AttackPathFinder()

    @Test
    fun `returns cheapest path per destination`() {
        val paths = finder.candidatePaths(
            sources = listOf(AttackPathSource(countryId = "a", availableTroops = 20)),
            targetCountryIds = setOf("d", "e"),
            board = board(
                countries = mapOf(
                    "a" to country("a", "0", 20),
                    "b" to country("b", "1", 8),
                    "c" to country("c", "1", 1),
                    "d" to country("d", "1", 1),
                    "e" to country("e", "1", 3),
                ),
                edges = mapOf(
                    "a" to setOf("b", "c"),
                    "b" to setOf("d"),
                    "c" to setOf("d", "e"),
                ),
            ),
            rules = AttackPathRules(blockedOwnerIds = setOf("0")),
        )

        assertEquals(setOf("d", "e"), paths.mapNotNull(AttackPath::targetCountryId).toSet())
        assertEquals(listOf("c", "d"), paths.first { it.targetCountryId == "d" }.capturedCountryIds)
        assertEquals(4, paths.first { it.targetCountryId == "d" }.cost)
        assertEquals(listOf("c", "e"), paths.first { it.targetCountryId == "e" }.capturedCountryIds)
        assertEquals(6, paths.first { it.targetCountryId == "e" }.cost)
    }

    @Test
    fun `rejects paths over source capacity`() {
        val paths = finder.candidatePaths(
            sources = listOf(AttackPathSource(countryId = "a", availableTroops = 3)),
            targetCountryIds = setOf("d"),
            board = board(
                countries = mapOf(
                    "a" to country("a", "0", 20),
                    "c" to country("c", "1", 1),
                    "d" to country("d", "1", 1),
                ),
                edges = mapOf(
                    "a" to setOf("c"),
                    "c" to setOf("d"),
                ),
            ),
            rules = AttackPathRules(blockedOwnerIds = setOf("0")),
        )

        assertTrue(paths.isEmpty())
    }

    @Test
    fun `respects max depth`() {
        val paths = finder.candidatePaths(
            sources = listOf(AttackPathSource(countryId = "a", availableTroops = 20)),
            targetCountryIds = setOf("d"),
            board = board(
                countries = mapOf(
                    "a" to country("a", "0", 20),
                    "c" to country("c", "1", 1),
                    "d" to country("d", "1", 1),
                ),
                edges = mapOf(
                    "a" to setOf("c"),
                    "c" to setOf("d"),
                ),
            ),
            rules = AttackPathRules(
                blockedOwnerIds = setOf("0"),
                maxDepth = 1,
            ),
        )

        assertTrue(paths.isEmpty())
    }

    @Test
    fun `does not enter blocked countries`() {
        val paths = finder.candidatePaths(
            sources = listOf(AttackPathSource(countryId = "a", availableTroops = 20)),
            targetCountryIds = setOf("d"),
            board = board(
                countries = mapOf(
                    "a" to country("a", "0", 20),
                    "b" to country("b", "1", 1),
                    "c" to country("c", "1", 1),
                    "d" to country("d", "1", 1),
                ),
                edges = mapOf(
                    "a" to setOf("b", "c"),
                    "b" to setOf("d"),
                    "c" to setOf("d"),
                ),
            ),
            rules = AttackPathRules(
                blockedOwnerIds = setOf("0"),
                blockedCountryIds = setOf("c"),
            ),
        )

        assertEquals(listOf("b", "d"), paths.single().capturedCountryIds)
    }

    @Test
    fun `returns cheapest path per destination using drafted troop multiplier`() {
        val paths = finder.candidatePaths(
            sources = listOf(
                AttackPathSource(
                    countryId = "a",
                    availableTroops = 20,
                    draftedTroops = 0,
                ),
                AttackPathSource(
                    countryId = "b",
                    availableTroops = 4,
                    draftedTroops = 3,
                ),
            ),
            targetCountryIds = setOf("y"),
            board = board(
                countries = mapOf(
                    "a" to country("a", "0", 20),
                    "b" to country("b", "0", 1),
                    "z" to country("z", "1", 1),
                    "y" to country("y", "1", 2),
                ),
                edges = mapOf(
                    "a" to setOf("z"),
                    "z" to setOf("y"),
                    "b" to setOf("y"),
                ),
            ),
            rules = AttackPathRules(
                blockedOwnerIds = setOf("0"),
                draftedTroopMultiplier = 3,
            ),
        )

        val path = paths.single()
        assertEquals(listOf("z", "y"), path.capturedCountryIds)
        assertEquals(5, path.captureCost)
        assertEquals(0, path.draftedTroopsUsed)
        assertEquals(5, path.cost)
    }

    private fun country(
        countryId: String,
        ownerId: String,
        troops: Int,
    ): AttackCountry =
        AttackCountry(
            countryId = countryId,
            ownerId = ownerId,
            troopCount = troops,
        )

    private fun board(
        countries: Map<String, AttackCountry>,
        edges: Map<String, Set<String>>,
    ): AttackBoard {
        val adjacency = countries.keys.associateWith { countryId ->
            val forward = edges[countryId].orEmpty()
            val reverse = edges
                .filterValues { targets -> countryId in targets }
                .keys
            forward + reverse
        }
        return AttackBoard(
            countries = countries,
            connectedCountries = adjacency,
        )
    }
}

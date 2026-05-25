package com.lithylabs.allies.game

import com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path.*
import kotlin.test.*

class AttackForestBuilderTest {
    private val builder = AttackForestBuilder()

    @Test
    fun `uses split roots when connector is expensive`() {
        val forest = builder.buildForest(
            roots = listOf(
                AttackForestRoot(countryId = "a", availableTroops = 20),
                AttackForestRoot(countryId = "b", availableTroops = 4, draftedTroops = 3),
            ),
            targetCountryIds = setOf("y", "z"),
            board = captureChoiceBoard(dTroops = 10),
            rules = AttackForestRules(
                pathRules = AttackPathRules(blockedOwnerIds = setOf("0")),
                rootSwitchPenalty = 3,
            ),
        )

        assertEquals(listOf("a", "b"), forest.roots.map(AttackTarget::countryId))
        assertEquals(listOf("z"), forest.roots.first { it.countryId == "a" }.targets.map(AttackTarget::countryId))
        assertEquals(listOf("y"), forest.roots.first { it.countryId == "b" }.targets.map(AttackTarget::countryId))
        assertEquals(listOf("z", "y"), forest.executionTargets().map(AttackTarget::countryId))
        assertTrue(forest.unreachableCountryIds.isEmpty())
    }

    @Test
    fun `continues from largest stack when connector is cheap`() {
        val forest = builder.buildForest(
            roots = listOf(
                AttackForestRoot(countryId = "a", availableTroops = 20),
                AttackForestRoot(countryId = "b", availableTroops = 4, draftedTroops = 3),
            ),
            targetCountryIds = setOf("y", "z"),
            board = captureChoiceBoard(dTroops = 1),
            rules = AttackForestRules(
                pathRules = AttackPathRules(blockedOwnerIds = setOf("0")),
                rootSwitchPenalty = 3,
            ),
        )

        assertEquals(listOf("a"), forest.roots.map(AttackTarget::countryId))
        val z = forest.roots.single().targets.single()
        assertEquals("z", z.countryId)
        val d = z.targets.single()
        assertEquals("d", d.countryId)
        assertEquals("y", d.targets.single().countryId)
        assertEquals(listOf("z", "d", "y"), forest.executionTargets().map(AttackTarget::countryId))
        assertTrue(forest.unreachableCountryIds.isEmpty())
    }

    @Test
    fun `prefers equal cost continuation from tree node over branching from root`() {
        val forest = builder.buildForest(
            roots = listOf(AttackForestRoot(countryId = "a", availableTroops = 20)),
            targetCountryIds = setOf("b", "c"),
            board = board(
                countries = mapOf(
                    "a" to country("a", "0", 20),
                    "b" to country("b", "1", 1),
                    "c" to country("c", "1", 1),
                ),
                edges = mapOf(
                    "a" to setOf("b", "c"),
                    "b" to setOf("c"),
                ),
            ),
            rules = AttackForestRules(
                pathRules = AttackPathRules(blockedOwnerIds = setOf("0")),
            ),
        )

        val b = forest.roots.single().targets.single()
        assertEquals("b", b.countryId)
        assertEquals(listOf("c"), b.targets.map(AttackTarget::countryId))
        assertEquals(listOf("b", "c"), forest.executionTargets().map(AttackTarget::countryId))
    }

    @Test
    fun `returns forest with unreachable country ids when no target can be reached`() {
        val forest = builder.buildForest(
            roots = listOf(AttackForestRoot(countryId = "a", availableTroops = 2)),
            targetCountryIds = setOf("z"),
            board = captureChoiceBoard(dTroops = 1),
            rules = AttackForestRules(
                pathRules = AttackPathRules(blockedOwnerIds = setOf("0")),
            ),
        )

        assertTrue(forest.roots.single().targets.isEmpty())
        assertEquals(setOf("z"), forest.unreachableCountryIds)
    }

    @Test
    fun `keeps reachable targets and reports remaining unreachable country ids`() {
        val forest = builder.buildForest(
            roots = listOf(AttackForestRoot(countryId = "a", availableTroops = 6)),
            targetCountryIds = setOf("z", "missing"),
            board = captureChoiceBoard(dTroops = 1),
            rules = AttackForestRules(
                pathRules = AttackPathRules(blockedOwnerIds = setOf("0")),
            ),
        )

        assertEquals(listOf("z"), forest.executionTargets().map(AttackTarget::countryId))
        assertEquals(setOf("missing"), forest.unreachableCountryIds)
    }

    private fun captureChoiceBoard(dTroops: Int): AttackBoard =
        board(
            countries = mapOf(
                "a" to country("a", "0", 20),
                "b" to country("b", "0", 1),
                "y" to country("y", "1", 2),
                "z" to country("z", "1", 5),
                "d" to country("d", "1", dTroops),
            ),
            edges = mapOf(
                "a" to setOf("z"),
                "z" to setOf("d"),
                "d" to setOf("y"),
                "b" to setOf("y"),
            ),
        )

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

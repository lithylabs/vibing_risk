package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Finds owned country networks on an [AttackBoard].
 */
class CountryNetworkFinder {
    /**
     * Returns the owner-controlled network connected to owned continent seed countries.
     */
    fun findContinentNetwork(
        seedCountryIds: Set<String>,
        ownerId: String,
        board: AttackBoard,
    ): Set<String> {
        val visited = seedCountryIds
            .filter { countryId -> board.countries[countryId]?.ownerId == ownerId }
            .toMutableSet()
        val queue = visited.toMutableList()
        var queueIndex = 0

        while (queueIndex < queue.size) {
            val countryId = queue[queueIndex]
            queueIndex += 1
            board.connectedCountries[countryId].orEmpty().forEach { connectedCountryId ->
                if (connectedCountryId in visited) {
                    return@forEach
                }
                if (board.countries[connectedCountryId]?.ownerId != ownerId) {
                    return@forEach
                }
                visited += connectedCountryId
                queue += connectedCountryId
            }
        }

        return visited
    }
}

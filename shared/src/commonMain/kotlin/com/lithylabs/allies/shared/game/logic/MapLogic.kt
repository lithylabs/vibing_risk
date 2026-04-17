package com.lithylabs.allies.shared.game.logic

import com.lithylabs.allies.shared.game.model.*
import com.lithylabs.allies.shared.game.model.map.*

object MapLogic {
    fun controlledContinents(
        mapConfig: MapConfig,
        countries: Map<String, CountryState>,
        playerId: Int,
    ): List<ContinentConfig> = mapConfig.continents.filter { continent ->
        continent.countryIds.isNotEmpty() &&
            continent.countryIds.all { countryId -> countries[countryId]?.ownerId == playerId }
    }

    fun continentBonus(
        mapConfig: MapConfig,
        countries: Map<String, CountryState>,
        playerId: Int,
    ): Int = controlledContinents(mapConfig, countries, playerId).sumOf { it.troopBonus }

    fun areAdjacent(
        mapConfig: MapConfig,
        sourceCountry: String,
        targetCountry: String,
    ): Boolean {
        val source = mapConfig.countries.firstOrNull { it.id == sourceCountry } ?: return false
        val target = mapConfig.countries.firstOrNull { it.id == targetCountry } ?: return false
        return targetCountry in source.connectedCountries || sourceCountry in target.connectedCountries
    }

    fun connectedOwnedCountryIds(
        mapConfig: MapConfig,
        countries: Map<String, CountryData>,
        sourceCountry: String,
    ): Set<String> = connectedOwnedCountryIds(
        mapConfig = mapConfig,
        sourceCountry = sourceCountry,
    ) { countryId -> countries[countryId]?.ownerId }

    private fun connectedOwnedCountryIds(
        mapConfig: MapConfig,
        sourceCountry: String,
        ownerIdFor: (String) -> Int?,
    ): Set<String> {
        val ownerId = ownerIdFor(sourceCountry) ?: return emptySet()
        val visited = mutableSetOf<String>()
        val pending = ArrayDeque<String>()
        pending.add(sourceCountry)

        while (pending.isNotEmpty()) {
            val countryId = pending.removeFirst()
            if (!visited.add(countryId)) continue

            adjacentCountryIds(mapConfig, countryId)
                .filter { adjacentCountryId -> ownerIdFor(adjacentCountryId) == ownerId }
                .filterNot { adjacentCountryId -> adjacentCountryId in visited }
                .forEach { adjacentCountryId -> pending.add(adjacentCountryId) }
        }

        return visited
    }

    fun adjacentCountryIds(
        mapConfig: MapConfig,
        countryId: String,
    ): Set<String> {
        val country = mapConfig.countries.firstOrNull { it.id == countryId } ?: return emptySet()
        val inboundCountryIds = mapConfig.countries
            .filter { countryId in it.connectedCountries }
            .map { it.id }
        return (country.connectedCountries + inboundCountryIds).toSet()
    }
}

package com.lithylabs.allies.ui

import allies.composeapp.generated.resources.*
import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlinx.serialization.json.*
import org.jetbrains.compose.resources.*

private const val MAP_RESOURCE_PATH = "files/og_map.json"

@OptIn(ExperimentalResourceApi::class)
suspend fun loadMapConfig(): MapConfig {
    val root = Json.parseToJsonElement(Res.readBytes(MAP_RESOURCE_PATH).decodeToString()).jsonObject
    return MapConfig(
        width = root.requireDouble("width"),
        height = root.requireDouble("height"),
        continents = root.optionalArray("continents").map { continent ->
            val continentJson = continent.jsonObject
            ContinentConfig(
                id = continentJson.requireString("id"),
                name = continentJson.requireString("name"),
                countryIds = continentJson.requireStringArray("countryIds"),
                troopBonus = continentJson.requireInt("troopBonus"),
            )
        },
        countries = root.requireArray("countries").map { country ->
            val countryJson = country.jsonObject
            MapCountryConfig(
                id = countryJson.requireString("id"),
                name = countryJson.requireString("name"),
                path = countryJson.requireString("path"),
                connectedCountries = countryJson.optionalStringArray("connectedCountries"),
            )
        },
    )
}

private fun JsonObject.requireArray(key: String): JsonArray =
    this[key]?.jsonArray ?: error("Missing '$key' array in $MAP_RESOURCE_PATH")

private fun JsonObject.optionalArray(key: String): JsonArray =
    this[key]?.jsonArray ?: JsonArray(emptyList())

private fun JsonObject.requireString(key: String): String =
    this[key]?.jsonPrimitive?.content ?: error("Missing '$key' in $MAP_RESOURCE_PATH")

private fun JsonObject.requireStringArray(key: String): List<String> =
    requireArray(key).map { element ->
        element.jsonPrimitive.content
    }

private fun JsonObject.optionalStringArray(key: String): List<String> =
    this[key]?.jsonArray?.map { element ->
        element.jsonPrimitive.content
    } ?: emptyList()

private fun JsonObject.requireDouble(key: String): Double =
    this[key]?.jsonPrimitive?.content?.toDoubleOrNull() ?: error("Missing '$key' in $MAP_RESOURCE_PATH")

private fun JsonObject.requireInt(key: String): Int =
    this[key]?.jsonPrimitive?.content?.toIntOrNull() ?: error("Missing '$key' in $MAP_RESOURCE_PATH")

package com.lithylabs.allies

import allies.composeapp.generated.resources.*
import kotlinx.serialization.json.*
import org.jetbrains.compose.resources.*

private const val MAP_RESOURCE_PATH = "files/og_map.json"

@OptIn(ExperimentalResourceApi::class)
suspend fun loadMapConfig(): MapConfig {
    val root = Json.parseToJsonElement(Res.readBytes(MAP_RESOURCE_PATH).decodeToString()).jsonObject
    return MapConfig(
        width = root.requireDouble("width"),
        height = root.requireDouble("height"),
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

private fun JsonObject.requireString(key: String): String =
    this[key]?.jsonPrimitive?.content ?: error("Missing '$key' in $MAP_RESOURCE_PATH")

private fun JsonObject.optionalStringArray(key: String): List<String> =
    this[key]?.jsonArray?.map { element ->
        element.jsonPrimitive.content
    } ?: emptyList()

private fun JsonObject.requireDouble(key: String): Double =
    this[key]?.jsonPrimitive?.content?.toDoubleOrNull() ?: error("Missing '$key' in $MAP_RESOURCE_PATH")

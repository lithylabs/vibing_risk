package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlinx.serialization.json.*
import java.nio.file.*
import kotlin.test.*

class MapParserTest {

    private fun buildTestDir(testName: String): Path {
        val directory = Path.of("build", "map-parser-tests", testName)
        Files.createDirectories(directory)
        return directory
    }

    @Test
    fun `parseCountriesLayer extracts only paths from countries layer`() {
        val svg = """
            <svg viewBox="0 0 100 50" xmlns="http://www.w3.org/2000/svg" xmlns:inkscape="http://www.inkscape.org/namespaces/inkscape">
              <g id="background">
                <path id="ocean" d="M 0 0 L 10 0" />
              </g>
              <g id="layer1" inkscape:label="countries">
                <path id="alpha_land" d="M 1 1 L 2 2" transform="matrix(1,0,0,1,0,0)" />
                <path id="beta_land" d="M 3 3 L 4 4" />
              </g>
            </svg>
        """.trimIndent()

        val config = MapParser.parseCountriesLayer(svg)

        assertEquals(100.0, config.width)
        assertEquals(50.0, config.height)
        assertEquals(2, config.countries.size)
        assertEquals("alpha_land", config.countries[0].id)
        assertEquals("alpha land", config.countries[0].name)
        assertEquals("M 1 1 L 2 2", config.countries[0].path)
    }

    @Test
    fun `parseCountriesLayer applies matrix transform into output path`() {
        val svg = """
            <svg viewBox="0 0 100 100" xmlns="http://www.w3.org/2000/svg" xmlns:inkscape="http://www.inkscape.org/namespaces/inkscape">
              <g id="layer1" inkscape:label="countries">
                <path id="alpha_land" d="M 1 1 L 2 2" transform="matrix(2,0,0,3,10,20)" />
              </g>
            </svg>
        """.trimIndent()

        val config = MapParser.parseCountriesLayer(svg)

        assertEquals("M 12 23 L 14 26", config.countries[0].path)
    }

    @Test
    fun `toJson exports map config`() {
        val config = MapConfig(
            width = 100.0,
            height = 50.0,
            continents = listOf(
                ContinentConfig(
                    id = "alpha_continent",
                    name = "Alpha Continent",
                    countryIds = listOf("alpha_land"),
                    troopBonus = 2,
                )
            ),
            countries = listOf(
                MapCountryConfig(
                    id = "alpha_land",
                    name = "Alpha Land",
                    path = "M 1 1 L 2 2",
                    connectedCountries = listOf("beta_land"),
                )
            ),
        )

        val json = MapParser.toJson(config)
        val root = Json.parseToJsonElement(json).jsonObject

        assertEquals(100.0, root["width"]?.jsonPrimitive?.content?.toDouble())
        assertEquals(50.0, root["height"]?.jsonPrimitive?.content?.toDouble())
        assertTrue(root["layerId"] == null)
        assertTrue(root["layerLabel"] == null)
        assertTrue(root["viewBox"] == null)
        val continents = root["continents"]?.jsonArray
        assertNotNull(continents)
        assertEquals("alpha_continent", continents[0].jsonObject["id"]?.jsonPrimitive?.content)
        assertEquals(2, continents[0].jsonObject["troopBonus"]?.jsonPrimitive?.content?.toInt())
        val countries = root["countries"]?.jsonArray
        assertNotNull(countries)
        assertEquals(1, countries.size)
        assertEquals("alpha_land", countries[0].jsonObject["id"]?.jsonPrimitive?.content)
        assertEquals("Alpha Land", countries[0].jsonObject["name"]?.jsonPrimitive?.content)
        assertTrue(countries[0].jsonObject.containsKey("path"))
        val connectedCountries = countries[0].jsonObject["connectedCountries"]?.jsonArray
        assertNotNull(connectedCountries)
        assertEquals("beta_land", connectedCountries[0].jsonPrimitive.content)
    }

    @Test
    fun `exportCountriesLayerJson writes json next to svg`() {
        val svgPath = buildTestDir("sample-map").resolve("sample_map.svg")
        val svg = """
            <svg viewBox="0 0 100 50" xmlns="http://www.w3.org/2000/svg" xmlns:inkscape="http://www.inkscape.org/namespaces/inkscape">
              <g id="layer1" inkscape:label="countries">
                <path id="alpha_land" d="M 1 1 L 2 2" />
              </g>
            </svg>
        """.trimIndent()
        Files.writeString(svgPath, svg)

        val outputPath = Path.of(MapParser.exportCountriesLayerJson(svgPath.toString()))
        val json = Files.readString(outputPath)
        val root = Json.parseToJsonElement(json).jsonObject

        assertEquals(svgPath.resolveSibling("sample_map.json"), outputPath)
        assertEquals(1, root["countries"]?.jsonArray?.size)
    }

    @Test
    fun `exportCountriesLayerJson exports provided og_map resource`() {
        val resourceStream = javaClass.getResourceAsStream("/maps/og_map.svg")
        assertNotNull(resourceStream, "Expected /maps/og_map.svg in test resources")

        val svgPath = buildTestDir("og-map").resolve("og_map.svg")
        resourceStream.use { input ->
            Files.copy(input, svgPath, StandardCopyOption.REPLACE_EXISTING)
        }

        val outputPath = Path.of(MapParser.exportCountriesLayerJson(svgPath.toString()))
        val json = Files.readString(outputPath)
        val root = Json.parseToJsonElement(json).jsonObject
        val countries = root["countries"]?.jsonArray
        val countryIds = countries
            ?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.content }
            ?.toSet()
            ?: emptySet()

        assertEquals(svgPath.resolveSibling("og_map.json"), outputPath)
        assertEquals(508.0, root["width"]?.jsonPrimitive?.content?.toDouble())
        assertEquals(285.75, root["height"]?.jsonPrimitive?.content?.toDouble())
        assertEquals(42, countries?.size)
        assertTrue(countryIds.contains("alaska"))
        assertTrue(countryIds.contains("western_australia"))
    }
}

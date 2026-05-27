package com.lithylabs.allies

import com.lithylabs.allies.shared.feature.game.domain.state.map.*
import kotlinx.serialization.json.*
import org.w3c.dom.*
import org.xml.sax.*
import java.io.*
import java.math.*
import java.nio.file.*
import javax.xml.*
import javax.xml.parsers.*
import kotlin.math.*

object MapParser {

    fun parseCountriesLayer(
        svgContent: String,
        countriesLayerName: String = "countries",
    ): MapConfig {
        val document = parseSvg(svgContent)
        val svgRoot = document.documentElement
        val countriesLayer = findCountriesLayer(svgRoot, countriesLayerName)
            ?: throw IllegalArgumentException(
                "Could not find countries layer '$countriesLayerName' by id or label."
            )

        val viewBox = svgRoot.getAttribute("viewBox").trim().ifEmpty { null }
        val parsedViewBox = parseViewBox(viewBox)
        val width = parsedViewBox?.width
            ?: parseDimension(svgRoot.getAttribute("width"))
            ?: throw IllegalArgumentException("Could not determine screen width from viewBox or width.")
        val height = parsedViewBox?.height
            ?: parseDimension(svgRoot.getAttribute("height"))
            ?: throw IllegalArgumentException("Could not determine screen height from viewBox or height.")

        val globalOffsetX = -(parsedViewBox?.minX ?: 0.0)
        val globalOffsetY = -(parsedViewBox?.minY ?: 0.0)

        val pathNodes = countriesLayer.getElementsByTagNameNS("*", "path")
        val countries = buildList {
            var unnamedCounter = 1
            for (index in 0 until pathNodes.length) {
                val pathElement = pathNodes.item(index) as? Element ?: continue
                val rawPathData = pathElement.getAttribute("d").trim()
                if (rawPathData.isEmpty()) continue

                val rawId = pathElement.getAttribute("id").trim()
                val id = if (rawId.isNotEmpty()) rawId else "country_$unnamedCounter"
                if (rawId.isEmpty()) unnamedCounter++

                val label = pathElement.getAttribute("inkscape:label").trim()
                val name = if (label.isNotEmpty()) label else id.replace('_', ' ')

                val transform = parseTransform(pathElement.getAttribute("transform"))
                val normalizedPath = normalizePathData(
                    pathData = rawPathData,
                    transform = transform,
                    globalOffsetX = globalOffsetX,
                    globalOffsetY = globalOffsetY,
                )

                add(
                    MapCountryConfig(
                        id = id,
                        name = name,
                        path = normalizedPath,
                    )
                )
            }
        }

        return MapConfig(
            width = width,
            height = height,
            countries = countries,
        )
    }

    fun toJson(
        config: MapConfig,
        pretty: Boolean = true,
    ): String {
        val root = buildJsonObject {
            put("width", JsonPrimitive(config.width))
            put("height", JsonPrimitive(config.height))
            put(
                "continents",
                buildJsonArray {
                    config.continents.forEach { continent ->
                        add(
                            buildJsonObject {
                                put("id", JsonPrimitive(continent.id))
                                put("name", JsonPrimitive(continent.name))
                                put(
                                    "countryIds",
                                    buildJsonArray {
                                        continent.countryIds.forEach { countryId ->
                                            add(JsonPrimitive(countryId))
                                        }
                                    }
                                )
                                put("troopBonus", JsonPrimitive(continent.troopBonus))
                            }
                        )
                    }
                }
            )
            put(
                "countries",
                buildJsonArray {
                    config.countries.forEach { country ->
                        add(
                            buildJsonObject {
                                put("id", JsonPrimitive(country.id))
                                put("name", JsonPrimitive(country.name))
                                put("path", JsonPrimitive(country.path))
                                put(
                                    "connectedCountries",
                                    buildJsonArray {
                                        country.connectedCountries.forEach { connectedCountry ->
                                            add(JsonPrimitive(connectedCountry))
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
            )
        }

        return Json { prettyPrint = pretty }.encodeToString(JsonObject.serializer(), root)
    }

    fun exportCountriesLayerJson(
        svgFilePath: String,
        countriesLayerName: String = "countries",
        pretty: Boolean = true,
    ): String {
        val svgPath = Path.of(svgFilePath)
        val svgContent = Files.readString(svgPath)
        val config = parseCountriesLayer(
            svgContent = svgContent,
            countriesLayerName = countriesLayerName,
        )
        val json = toJson(config, pretty = pretty)
        val jsonPath = svgPath.resolveSibling("${svgPath.fileName.toString().substringBeforeLast(".")}.json")
        Files.writeString(jsonPath, json)
        return jsonPath.toString()
    }

    private fun parseSvg(svgContent: String) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        setFeature("http://xml.org/sax/features/external-general-entities", false)
        setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
        setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
    }.newDocumentBuilder().parse(InputSource(StringReader(svgContent)))

    private fun findCountriesLayer(
        svgRoot: Element,
        countriesLayerName: String,
    ): Element? {
        val layers = svgRoot.getElementsByTagNameNS("*", "g")
        for (index in 0 until layers.length) {
            val layer = layers.item(index) as? Element ?: continue
            val id = layer.getAttribute("id").trim()
            val inkscapeLabel = layer.getAttribute("inkscape:label").trim()
            val label = layer.getAttribute("label").trim()
            if (
                id.equals(countriesLayerName, ignoreCase = true) ||
                inkscapeLabel.equals(countriesLayerName, ignoreCase = true) ||
                label.equals(countriesLayerName, ignoreCase = true)
            ) {
                return layer
            }
        }
        return null
    }

    private fun parseDimension(raw: String): Double? = raw.trim()
        .takeIf { it.isNotEmpty() }
        ?.let { numberRegex.find(it)?.value?.toDoubleOrNull() }

    private fun parseViewBox(viewBox: String?): ViewBox? {
        if (viewBox.isNullOrBlank()) return null
        val values = viewBox.trim().split(Regex("[\\s,]+"))
            .mapNotNull { it.toDoubleOrNull() }
        if (values.size != 4) return null
        return ViewBox(
            minX = values[0],
            minY = values[1],
            width = values[2],
            height = values[3],
        )
    }

    private fun parseTransform(rawTransform: String?): AffineTransform {
        val value = rawTransform?.trim().orEmpty()
        if (value.isEmpty()) return AffineTransform.IDENTITY

        val matrixMatch = Regex("^matrix\\(([^)]*)\\)$").matchEntire(value)
            ?: throw IllegalArgumentException("Unsupported transform '$value'. Expected matrix(a,b,c,d,e,f).")

        val parts = matrixMatch.groupValues[1]
            .split(Regex("[\\s,]+"))
            .filter { it.isNotBlank() }
            .map { it.toDoubleOrNull() ?: error("Invalid transform number '$it'.") }
        require(parts.size == 6) { "Transform matrix must have 6 values: '$value'" }

        return AffineTransform(
            a = parts[0],
            b = parts[1],
            c = parts[2],
            d = parts[3],
            e = parts[4],
            f = parts[5],
        )
    }

    private fun normalizePathData(
        pathData: String,
        transform: AffineTransform,
        globalOffsetX: Double,
        globalOffsetY: Double,
    ): String {
        val tokens = PathTokenizer(pathData)
        val output = mutableListOf<String>()

        var currentX = 0.0
        var currentY = 0.0
        var subPathStartX = 0.0
        var subPathStartY = 0.0
        var previousCommand: Char? = null
        var previousCubicControlX: Double? = null
        var previousCubicControlY: Double? = null
        var previousQuadControlX: Double? = null
        var previousQuadControlY: Double? = null

        fun add(command: Char, vararg values: Double) {
            val rendered = if (values.isEmpty()) {
                command.toString()
            } else {
                "$command ${values.joinToString(" ") { formatNumber(it) }}"
            }
            output += rendered
        }

        fun transformPoint(x: Double, y: Double): Pair<Double, Double> = transform.applyToPoint(
            x = x,
            y = y,
            offsetX = globalOffsetX,
            offsetY = globalOffsetY,
        )

        fun transformVector(x: Double, y: Double): Pair<Double, Double> = transform.applyToVector(x, y)

        while (tokens.hasMore()) {
            val command = if (tokens.peekIsCommand()) tokens.nextCommand() else previousCommand
                ?: throw IllegalArgumentException("Path data is missing initial command.")

            when (command) {
                'M', 'm' -> {
                    var isFirstPair = true
                    while (tokens.hasMore() && !tokens.peekIsCommand()) {
                        val rawX = tokens.nextNumber()
                        val rawY = tokens.nextNumber()
                        val absX = if (command == 'm') currentX + rawX else rawX
                        val absY = if (command == 'm') currentY + rawY else rawY
                        val (x, y) = transformPoint(absX, absY)

                        if (isFirstPair) {
                            add('M', x, y)
                            subPathStartX = absX
                            subPathStartY = absY
                            isFirstPair = false
                        } else {
                            add('L', x, y)
                        }

                        currentX = absX
                        currentY = absY
                    }
                    previousCubicControlX = null
                    previousCubicControlY = null
                    previousQuadControlX = null
                    previousQuadControlY = null
                }

                'L', 'l' -> {
                    while (tokens.hasMore() && !tokens.peekIsCommand()) {
                        val rawX = tokens.nextNumber()
                        val rawY = tokens.nextNumber()
                        val absX = if (command == 'l') currentX + rawX else rawX
                        val absY = if (command == 'l') currentY + rawY else rawY
                        val (x, y) = transformPoint(absX, absY)
                        add('L', x, y)
                        currentX = absX
                        currentY = absY
                    }
                    previousCubicControlX = null
                    previousCubicControlY = null
                    previousQuadControlX = null
                    previousQuadControlY = null
                }

                'H', 'h' -> {
                    while (tokens.hasMore() && !tokens.peekIsCommand()) {
                        val rawX = tokens.nextNumber()
                        val absX = if (command == 'h') currentX + rawX else rawX
                        val absY = currentY
                        val (x, y) = transformPoint(absX, absY)
                        add('L', x, y)
                        currentX = absX
                        currentY = absY
                    }
                    previousCubicControlX = null
                    previousCubicControlY = null
                    previousQuadControlX = null
                    previousQuadControlY = null
                }

                'V', 'v' -> {
                    while (tokens.hasMore() && !tokens.peekIsCommand()) {
                        val rawY = tokens.nextNumber()
                        val absX = currentX
                        val absY = if (command == 'v') currentY + rawY else rawY
                        val (x, y) = transformPoint(absX, absY)
                        add('L', x, y)
                        currentX = absX
                        currentY = absY
                    }
                    previousCubicControlX = null
                    previousCubicControlY = null
                    previousQuadControlX = null
                    previousQuadControlY = null
                }

                'C', 'c' -> {
                    while (tokens.hasMore() && !tokens.peekIsCommand()) {
                        val c1xRaw = tokens.nextNumber()
                        val c1yRaw = tokens.nextNumber()
                        val c2xRaw = tokens.nextNumber()
                        val c2yRaw = tokens.nextNumber()
                        val xRaw = tokens.nextNumber()
                        val yRaw = tokens.nextNumber()

                        val c1xAbs = if (command == 'c') currentX + c1xRaw else c1xRaw
                        val c1yAbs = if (command == 'c') currentY + c1yRaw else c1yRaw
                        val c2xAbs = if (command == 'c') currentX + c2xRaw else c2xRaw
                        val c2yAbs = if (command == 'c') currentY + c2yRaw else c2yRaw
                        val xAbs = if (command == 'c') currentX + xRaw else xRaw
                        val yAbs = if (command == 'c') currentY + yRaw else yRaw

                        val (tc1x, tc1y) = transformPoint(c1xAbs, c1yAbs)
                        val (tc2x, tc2y) = transformPoint(c2xAbs, c2yAbs)
                        val (tx, ty) = transformPoint(xAbs, yAbs)

                        add('C', tc1x, tc1y, tc2x, tc2y, tx, ty)

                        previousCubicControlX = c2xAbs
                        previousCubicControlY = c2yAbs
                        previousQuadControlX = null
                        previousQuadControlY = null
                        currentX = xAbs
                        currentY = yAbs
                    }
                }

                'S', 's' -> {
                    while (tokens.hasMore() && !tokens.peekIsCommand()) {
                        val c2xRaw = tokens.nextNumber()
                        val c2yRaw = tokens.nextNumber()
                        val xRaw = tokens.nextNumber()
                        val yRaw = tokens.nextNumber()

                        val reflectedC1x = if (previousCommand == 'C' || previousCommand == 'c' || previousCommand == 'S' || previousCommand == 's') {
                            2 * currentX - (previousCubicControlX ?: currentX)
                        } else {
                            currentX
                        }
                        val reflectedC1y = if (previousCommand == 'C' || previousCommand == 'c' || previousCommand == 'S' || previousCommand == 's') {
                            2 * currentY - (previousCubicControlY ?: currentY)
                        } else {
                            currentY
                        }

                        val c2xAbs = if (command == 's') currentX + c2xRaw else c2xRaw
                        val c2yAbs = if (command == 's') currentY + c2yRaw else c2yRaw
                        val xAbs = if (command == 's') currentX + xRaw else xRaw
                        val yAbs = if (command == 's') currentY + yRaw else yRaw

                        val (tc1x, tc1y) = transformPoint(reflectedC1x, reflectedC1y)
                        val (tc2x, tc2y) = transformPoint(c2xAbs, c2yAbs)
                        val (tx, ty) = transformPoint(xAbs, yAbs)

                        add('C', tc1x, tc1y, tc2x, tc2y, tx, ty)

                        previousCubicControlX = c2xAbs
                        previousCubicControlY = c2yAbs
                        previousQuadControlX = null
                        previousQuadControlY = null
                        currentX = xAbs
                        currentY = yAbs
                    }
                }

                'Q', 'q' -> {
                    while (tokens.hasMore() && !tokens.peekIsCommand()) {
                        val c1xRaw = tokens.nextNumber()
                        val c1yRaw = tokens.nextNumber()
                        val xRaw = tokens.nextNumber()
                        val yRaw = tokens.nextNumber()

                        val c1xAbs = if (command == 'q') currentX + c1xRaw else c1xRaw
                        val c1yAbs = if (command == 'q') currentY + c1yRaw else c1yRaw
                        val xAbs = if (command == 'q') currentX + xRaw else xRaw
                        val yAbs = if (command == 'q') currentY + yRaw else yRaw

                        val (tc1x, tc1y) = transformPoint(c1xAbs, c1yAbs)
                        val (tx, ty) = transformPoint(xAbs, yAbs)

                        add('Q', tc1x, tc1y, tx, ty)

                        previousQuadControlX = c1xAbs
                        previousQuadControlY = c1yAbs
                        previousCubicControlX = null
                        previousCubicControlY = null
                        currentX = xAbs
                        currentY = yAbs
                    }
                }

                'T', 't' -> {
                    while (tokens.hasMore() && !tokens.peekIsCommand()) {
                        val xRaw = tokens.nextNumber()
                        val yRaw = tokens.nextNumber()

                        val reflectedQx = if (previousCommand == 'Q' || previousCommand == 'q' || previousCommand == 'T' || previousCommand == 't') {
                            2 * currentX - (previousQuadControlX ?: currentX)
                        } else {
                            currentX
                        }
                        val reflectedQy = if (previousCommand == 'Q' || previousCommand == 'q' || previousCommand == 'T' || previousCommand == 't') {
                            2 * currentY - (previousQuadControlY ?: currentY)
                        } else {
                            currentY
                        }

                        val xAbs = if (command == 't') currentX + xRaw else xRaw
                        val yAbs = if (command == 't') currentY + yRaw else yRaw

                        val (tqx, tqy) = transformPoint(reflectedQx, reflectedQy)
                        val (tx, ty) = transformPoint(xAbs, yAbs)

                        add('Q', tqx, tqy, tx, ty)

                        previousQuadControlX = reflectedQx
                        previousQuadControlY = reflectedQy
                        previousCubicControlX = null
                        previousCubicControlY = null
                        currentX = xAbs
                        currentY = yAbs
                    }
                }

                'A', 'a' -> {
                    while (tokens.hasMore() && !tokens.peekIsCommand()) {
                        val rx = tokens.nextNumber()
                        val ry = tokens.nextNumber()
                        val xAxisRotation = tokens.nextNumber()
                        val largeArcFlag = tokens.nextNumber().toInt()
                        val sweepFlag = tokens.nextNumber().toInt()
                        val xRaw = tokens.nextNumber()
                        val yRaw = tokens.nextNumber()

                        if (!transform.isAxisAlignedScaleTranslate) {
                            throw IllegalArgumentException(
                                "Arc commands with non-axis-aligned matrix transforms are not supported."
                            )
                        }

                        val xAbs = if (command == 'a') currentX + xRaw else xRaw
                        val yAbs = if (command == 'a') currentY + yRaw else yRaw
                        val (tx, ty) = transformPoint(xAbs, yAbs)
                        val (rxScaled, ryScaled) = transformVector(rx, ry)

                        add(
                            'A',
                            abs(rxScaled),
                            abs(ryScaled),
                            xAxisRotation,
                            largeArcFlag.toDouble(),
                            sweepFlag.toDouble(),
                            tx,
                            ty,
                        )

                        previousCubicControlX = null
                        previousCubicControlY = null
                        previousQuadControlX = null
                        previousQuadControlY = null
                        currentX = xAbs
                        currentY = yAbs
                    }
                }

                'Z', 'z' -> {
                    add('Z')
                    currentX = subPathStartX
                    currentY = subPathStartY
                    previousCubicControlX = null
                    previousCubicControlY = null
                    previousQuadControlX = null
                    previousQuadControlY = null
                }

                else -> throw IllegalArgumentException("Unsupported SVG command '$command'.")
            }

            previousCommand = command
        }

        return output.joinToString(" ")
    }

    private fun formatNumber(value: Double): String {
        val rounded = if (abs(value) < 1e-9) 0.0 else value
        return BigDecimal.valueOf(rounded).stripTrailingZeros().toPlainString()
    }

    private class PathTokenizer(private val input: String) {
        private var index = 0

        fun hasMore(): Boolean {
            skipSeparators()
            return index < input.length
        }

        fun peekIsCommand(): Boolean {
            skipSeparators()
            return index < input.length && input[index].isCommandLetter()
        }

        fun nextCommand(): Char {
            skipSeparators()
            if (index >= input.length || !input[index].isCommandLetter()) {
                throw IllegalArgumentException("Expected SVG command at position $index in '$input'.")
            }
            return input[index++]
        }

        fun nextNumber(): Double {
            skipSeparators()
            if (index >= input.length) {
                throw IllegalArgumentException("Expected number at end of SVG path data.")
            }

            val match = numberRegex.find(input, index)
                ?: throw IllegalArgumentException("Expected number at position $index in '$input'.")

            if (match.range.first != index) {
                throw IllegalArgumentException("Invalid number token at position $index in '$input'.")
            }

            index = match.range.last + 1
            return match.value.toDouble()
        }

        private fun skipSeparators() {
            while (index < input.length) {
                val c = input[index]
                if (c.isWhitespace() || c == ',') {
                    index++
                } else {
                    break
                }
            }
        }
    }

    private data class ViewBox(
        val minX: Double,
        val minY: Double,
        val width: Double,
        val height: Double,
    )

    private data class AffineTransform(
        val a: Double,
        val b: Double,
        val c: Double,
        val d: Double,
        val e: Double,
        val f: Double,
    ) {
        val isAxisAlignedScaleTranslate: Boolean
            get() = abs(b) < 1e-9 && abs(c) < 1e-9

        fun applyToPoint(
            x: Double,
            y: Double,
            offsetX: Double,
            offsetY: Double,
        ): Pair<Double, Double> = Pair(
            a * x + c * y + e + offsetX,
            b * x + d * y + f + offsetY,
        )

        fun applyToVector(x: Double, y: Double): Pair<Double, Double> = Pair(
            a * x + c * y,
            b * x + d * y,
        )

        companion object {
            val IDENTITY = AffineTransform(
                a = 1.0,
                b = 0.0,
                c = 0.0,
                d = 1.0,
                e = 0.0,
                f = 0.0,
            )
        }
    }

    private fun Char.isCommandLetter() = this in "MmLlHhVvCcSsQqTtAaZz"

    private val numberRegex = Regex("[+-]?(?:\\d*\\.\\d+|\\d+\\.?)(?:[eE][+-]?\\d+)?")
}

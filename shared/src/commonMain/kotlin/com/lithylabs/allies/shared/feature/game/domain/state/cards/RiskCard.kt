package com.lithylabs.allies.shared.feature.game.domain.state.cards

import kotlinx.serialization.*

@Serializable
data class RiskCard(
    val id: String,
    val symbol: RiskCardSymbol,
    val countryId: String? = null,
)

object RiskCardIds {
    fun country(countryId: String, symbol: RiskCardSymbol): String {
        require(symbol != RiskCardSymbol.Wild) { "Country cards cannot use the Wild symbol." }
        return "country:$countryId:${symbol.idToken}"
    }

    fun wild(index: Int): String = "wild:$index"

    fun parse(id: String): RiskCard? = when {
        id.startsWith(COUNTRY_PREFIX) -> parseCountry(id)
        id.startsWith(WILD_PREFIX) -> parseWild(id)
        else -> null
    }

    private fun parseCountry(id: String): RiskCard? {
        val payload = id.removePrefix(COUNTRY_PREFIX)
        val symbolSeparatorIndex = payload.lastIndexOf(':')
        if (symbolSeparatorIndex <= 0 || symbolSeparatorIndex == payload.lastIndex) {
            return null
        }
        val countryId = payload.substring(0, symbolSeparatorIndex)
        val symbol = symbolFromIdToken(payload.substring(symbolSeparatorIndex + 1)) ?: return null
        if (symbol == RiskCardSymbol.Wild) return null
        return RiskCard(
            id = id,
            symbol = symbol,
            countryId = countryId,
        )
    }

    private fun parseWild(id: String): RiskCard? {
        id.removePrefix(WILD_PREFIX).toIntOrNull() ?: return null
        return RiskCard(id = id, symbol = RiskCardSymbol.Wild)
    }

    private val RiskCardSymbol.idToken: String
        get() = when (this) {
            RiskCardSymbol.Infantry -> "infantry"
            RiskCardSymbol.Cavalry -> "cavalry"
            RiskCardSymbol.Artillery -> "artillery"
            RiskCardSymbol.Wild -> "wild"
        }

    private fun symbolFromIdToken(token: String): RiskCardSymbol? = when (token) {
        "infantry" -> RiskCardSymbol.Infantry
        "cavalry" -> RiskCardSymbol.Cavalry
        "artillery" -> RiskCardSymbol.Artillery
        "wild" -> RiskCardSymbol.Wild
        else -> null
    }

    private const val COUNTRY_PREFIX = "country:"
    private const val WILD_PREFIX = "wild:"
}

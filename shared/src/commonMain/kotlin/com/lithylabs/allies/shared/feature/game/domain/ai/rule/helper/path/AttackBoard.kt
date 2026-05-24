package com.lithylabs.allies.shared.feature.game.domain.ai.rule.helper.path

/**
 * Lightweight board view used by AI path planning.
 *
 * @property countries Country state keyed by country id.
 * @property connectedCountries map of country id to all connected country ids..
 */
data class AttackBoard(
    val countries: Map<String, AttackCountry>,
    val connectedCountries: Map<String, Set<String>>,
)

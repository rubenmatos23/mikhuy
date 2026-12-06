package com.crazyapps.mikhuy.model

import com.crazyapps.mikhuy.game.ConquestStats
import com.crazyapps.mikhuy.game.CountryState

/** Chef XP and level. The rules are not defined yet: the numbers come from the payloads. */
data class PlayerLevel(val xp: Int, val level: Int)

/** Progress of one country with recipes, as the home payload states it. */
data class CountryProgress(
    val code: CountryCode,
    val state: CountryState,
    val dishesCooked: Int,
    val dishesTotal: Int,
)

/** World map and its top bar (`GET /home`). */
data class Home(
    val player: PlayerLevel,
    val conquest: ConquestStats,
    val countries: Map<CountryCode, CountryProgress>,
) {
    /** A country missing from the payload is locked. */
    fun stateOf(code: CountryCode): CountryState = countries[code]?.state ?: CountryState.Locked
}

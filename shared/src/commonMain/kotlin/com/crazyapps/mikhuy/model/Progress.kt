package com.crazyapps.mikhuy.model

/**
 * The player's progress.
 *
 * [bestScores] holds the best AI score (0–100) per dish the player has attempted,
 * including attempts below the passing score.
 */
data class PlayerProgress(
    val bestScores: Map<DishId, Int> = emptyMap(),
    /** Stub: XP rules are not defined yet (see docs/mvp-spec.md), so this is a fixed sample value. */
    val chefXp: Int = 0,
    /** Stub, like [chefXp]. */
    val chefLevel: Int = 1,
)

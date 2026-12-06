package com.crazyapps.mikhuy.data.api.dto

import kotlinx.serialization.Serializable

/** `GET /home` (docs/api/home.json). */
@Serializable
data class HomeDto(
    val version: Int,
    val player: PlayerLevelDto,
    val progress: ProgressDto,
    val countries: List<HomeCountryDto>,
)

@Serializable
data class PlayerLevelDto(val xp: Int, val level: Int)

@Serializable
data class ProgressDto(val conquered: Int, val total: Int)

@Serializable
data class HomeCountryDto(
    val code: String,
    /** `not_started`, `in_progress` or `conquered`; kept as text so a new value never fails parsing. */
    val state: String,
    val dishesCooked: Int,
    val dishesTotal: Int,
)

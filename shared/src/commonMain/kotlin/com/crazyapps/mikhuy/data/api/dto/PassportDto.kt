package com.crazyapps.mikhuy.data.api.dto

import kotlinx.serialization.Serializable

/** `GET /passport` (docs/api/passport.json). */
@Serializable
data class PassportDto(
    val version: Int,
    val summary: PassportSummaryDto,
    val continents: List<PassportContinentDto>,
)

@Serializable
data class PassportContinentDto(
    val id: String,
    val name: String,
    val conquered: Int,
    val total: Int,
    val dishesCooked: Int,
    val countries: List<PassportCountryEntryDto>,
)

@Serializable
data class PassportCountryEntryDto(
    val code: String,
    val name: String,
    val state: String,
    val dishesCooked: Int,
    val dishesTotal: Int,
)

/** `GET /passport/countries/{code}` (docs/api/passport-country-ITA.json). */
@Serializable
data class PassportCountryDto(
    val version: Int,
    val code: String,
    val name: String,
    val continent: String? = null,
    val dishesCooked: Int,
    val dishesTotal: Int,
    val dishes: List<PassportDishDto>,
)

@Serializable
data class PassportDishDto(
    val dishId: String,
    val name: String,
    /** `cooked`, `tried` or `not_cooked`. */
    val status: String,
    val bestScore: Int? = null,
    val photoUrl: String? = null,
    val cookedAt: String? = null,
)

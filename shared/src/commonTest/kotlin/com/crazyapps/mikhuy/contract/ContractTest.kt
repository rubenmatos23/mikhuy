package com.crazyapps.mikhuy.contract

import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.StrictApiJson
import com.crazyapps.mikhuy.data.api.dto.AttemptResultDto
import com.crazyapps.mikhuy.data.api.dto.AuthSessionDto
import com.crazyapps.mikhuy.data.api.dto.HomeDto
import com.crazyapps.mikhuy.data.api.dto.PassportCountryDto
import com.crazyapps.mikhuy.data.api.dto.PassportDto
import com.crazyapps.mikhuy.data.api.dto.SettingsDto
import com.crazyapps.mikhuy.data.repo.toDomain
import com.crazyapps.mikhuy.game.ConquestStats
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.DishStatus
import com.crazyapps.mikhuy.model.PlayerLevel
import com.crazyapps.mikhuy.model.SignInProvider
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The example files in docs/api are the golden files of the API contract (docs/architecture.md, section 3).
 * They are embedded by the Gradle task generateContractFixtures.
 */
class ContractTest {

    /** Every golden file and how to parse it. A new file in docs/api must be added here. */
    private val parsers: Map<String, (Json, String) -> Any> = mapOf(
        "home.json" to { json, text -> json.decodeFromString<HomeDto>(text) },
        "settings.json" to { json, text -> json.decodeFromString<SettingsDto>(text) },
        "passport.json" to { json, text -> json.decodeFromString<PassportDto>(text) },
        "passport-country-ITA.json" to { json, text -> json.decodeFromString<PassportCountryDto>(text) },
        "auth-session.json" to { json, text -> json.decodeFromString<AuthSessionDto>(text) },
        "attempt-result.json" to { json, text -> json.decodeFromString<AttemptResultDto>(text) },
    )

    private fun golden(name: String) = ContractFixtures.files.getValue(name)

    @Test
    fun everyGoldenFileHasAParser() {
        assertEquals(parsers.keys, ContractFixtures.files.keys)
    }

    @Test
    fun everyGoldenFileParsesLenientlyAndStrictly() {
        for ((name, parse) in parsers) {
            parse(ApiJson, golden(name))
            // Strict: fails when the golden file has a field the DTO does not model.
            parse(StrictApiJson, golden(name))
        }
    }

    @Test
    fun unknownFieldsAndEnumValuesAreTolerated() {
        val home = golden("home.json")
            .replace("\"version\": 1,", "\"version\": 1, \"newTopLevel\": {\"a\": [1, 2]},")
            .replace("\"state\": \"conquered\"", "\"state\": \"contested\", \"rival\": \"u_0002\"")
        val domain = ApiJson.decodeFromString<HomeDto>(home).toDomain()
        // Unknown state: derived from the dish counts (5 of 5).
        assertEquals(CountryState.Conquered, domain.stateOf("PER"))
    }

    @Test
    fun theSessionHasBothTokensAndThePlayer() {
        val session = ApiJson.decodeFromString<AuthSessionDto>(golden("auth-session.json"))
        assertEquals("eyJhbGciOiJIUzI1NiJ9.access.example", session.accessToken)
        assertEquals("eyJhbGciOiJIUzI1NiJ9.refresh.example", session.refreshToken)
        assertFalse(session.isNewPlayer)
        assertEquals("u_0001", session.player.id)
        assertEquals("google", session.player.signInProvider)
        assertFalse("example" in session.toString(), "tokens must not be printed")
    }

    @Test
    fun homeMapsToTheMapStates() {
        val home = ApiJson.decodeFromString<HomeDto>(golden("home.json")).toDomain()
        assertEquals(PlayerLevel(xp = 95, level = 2), home.player)
        assertEquals(ConquestStats(conquered = 1, total = 30), home.conquest)
        assertEquals(CountryState.Conquered, home.stateOf("PER"))
        assertEquals(CountryState.InProgress, home.stateOf("MEX"))
        assertEquals(3, home.countries.getValue("MEX").dishesCooked)
        assertEquals(CountryState.NotStarted, home.stateOf("FRA"))
        // A map country missing from the list is locked.
        assertEquals(CountryState.Locked, home.stateOf("BRA"))
    }

    @Test
    fun theStatedStateWinsOverTheDishCounts() {
        val home = golden("home.json").replace(
            "{ \"code\": \"MEX\", \"state\": \"in_progress\"",
            "{ \"code\": \"MEX\", \"state\": \"conquered\"",
        )
        assertEquals(CountryState.Conquered, ApiJson.decodeFromString<HomeDto>(home).toDomain().stateOf("MEX"))
    }

    @Test
    fun settingsMapsTheProfileAndStats() {
        val settings = ApiJson.decodeFromString<SettingsDto>(golden("settings.json")).toDomain()
        assertEquals(SignInProvider.Google, settings.profile.signInProvider)
        assertEquals(LocalDate(2026, 11, 9), settings.profile.memberSince)
        assertNull(settings.profile.avatarUrl)
        assertEquals(3, settings.stats.streakWeeks)
        assertEquals(80, settings.stats.averageScore)
        assertEquals(15, settings.passport.dishesCooked)
        assertEquals(4, settings.preferences.defaultServings)
    }

    /** What the backend answers for a player who just signed up (captured from a local run). */
    private val newPlayerSettings = """
        {"version":1,"profile":{"id":"u_0003","displayName":"","email":null,"avatarUrl":null,"signInProvider":null,
        "memberSince":"2026-12-20","homeCountry":null},"stats":{"level":1,"xp":0,"dishesCooked":0,"averageScore":null,
        "bestScore":null,"countriesStarted":0,"streakWeeks":0},"passport":{"conquered":0,"total":6,"dishesCooked":0},
        "preferences":{"language":"en","units":"metric","defaultServings":4,"diet":[],"cookingReminders":true},
        "account":{"profileVisibility":"private","plan":"free"}}
    """.trimIndent()

    @Test
    fun settingsOfANewPlayerParseStrictlyWithItsNulls() {
        val settings = StrictApiJson.decodeFromString<SettingsDto>(newPlayerSettings).toDomain()
        assertNull(settings.profile.email)
        assertNull(settings.profile.signInProvider)
        assertNull(settings.profile.homeCountry)
        assertNull(settings.stats.averageScore)
        assertNull(settings.stats.bestScore)
        assertEquals(emptyList(), settings.preferences.diet)
        assertEquals(LocalDate(2026, 12, 20), settings.profile.memberSince)
    }

    @Test
    fun settingsCarryHomeCountryAvatarAndDietWhenSet() {
        val json = golden("settings.json")
            .replace("\"avatarUrl\": null", "\"avatarUrl\": \"https://example.test/a.png\"")
            .replace("\"homeCountry\": null", "\"homeCountry\": \"PER\"")
            .replace("\"diet\": []", "\"diet\": [\"vegetarian\", \"no-nuts\"]")
        val profile = StrictApiJson.decodeFromString<SettingsDto>(json).toDomain()
        assertEquals("https://example.test/a.png", profile.profile.avatarUrl)
        assertEquals("PER", profile.profile.homeCountry)
        assertEquals(listOf("vegetarian", "no-nuts"), profile.preferences.diet)
    }

    @Test
    fun passportKeepsTheContinentOrder() {
        val passport = ApiJson.decodeFromString<PassportDto>(golden("passport.json")).toDomain()
        assertEquals(
            listOf(ContinentId.SouthAmerica, ContinentId.NorthAmerica, ContinentId.Europe, ContinentId.Asia, ContinentId.Africa, ContinentId.Oceania),
            passport.continents.map { it.id },
        )
        val europe = passport.continent(ContinentId.Europe)!!
        assertEquals(listOf("CZE", "ITA", "FRA"), europe.countries.map { it.code })
        assertEquals(CountryState.NotStarted, europe.countries.last().state)
        assertTrue(passport.continent(ContinentId.Africa)!!.countries.isEmpty())
    }

    @Test
    fun anUnknownContinentIsSkipped() {
        val text = golden("passport.json").replace("\"id\": \"oceania\"", "\"id\": \"antarctica\"")
        val passport = ApiJson.decodeFromString<PassportDto>(text).toDomain()
        assertEquals(5, passport.continents.size)
    }

    @Test
    fun passportCountryMapsTheDishStatuses() {
        val italy = ApiJson.decodeFromString<PassportCountryDto>(golden("passport-country-ITA.json")).toDomain()
        assertEquals(ContinentId.Europe, italy.continent)
        assertEquals(
            listOf(DishStatus.Cooked, DishStatus.Cooked, DishStatus.Tried, DishStatus.NotCooked, DishStatus.NotCooked),
            italy.dishes.map { it.status },
        )
        val risotto = italy.dishes[2]
        assertEquals(42, risotto.bestScore)
        assertEquals(LocalDate(2026, 11, 29), risotto.cookedAt)
        assertNull(italy.dishes.last().cookedAt)
    }

    @Test
    fun attemptResultWithAPendingReview() {
        val result = ApiJson.decodeFromString<AttemptResultDto>(golden("attempt-result.json")).toDomain()
        assertEquals(42, result.score)
        assertFalse(result.counts)
        assertEquals(45, result.breakdown.resemblance)
        assertFalse(result.manualReview.canRequest)
        val pending = result.manualReview.pending!!
        assertEquals("Ceviche", pending.dishName)
        assertEquals(LocalDate(2026, 12, 3), pending.requestedAt)
    }
}

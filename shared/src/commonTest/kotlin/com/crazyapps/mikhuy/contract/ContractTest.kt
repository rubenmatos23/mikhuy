package com.crazyapps.mikhuy.contract

import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.StrictApiJson
import com.crazyapps.mikhuy.data.api.dto.AttemptResultDto
import com.crazyapps.mikhuy.data.api.dto.AuthSessionDto
import com.crazyapps.mikhuy.data.api.dto.CountryDishesDto
import com.crazyapps.mikhuy.data.api.dto.DishDto
import com.crazyapps.mikhuy.data.api.dto.DishStepsDto
import com.crazyapps.mikhuy.data.api.dto.HomeDto
import com.crazyapps.mikhuy.data.api.dto.PassportCountryDto
import com.crazyapps.mikhuy.data.api.dto.PassportDto
import com.crazyapps.mikhuy.data.api.dto.SettingsDto
import com.crazyapps.mikhuy.data.repo.toDomain
import com.crazyapps.mikhuy.game.ConquestStats
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.game.Servings
import com.crazyapps.mikhuy.model.Amount
import com.crazyapps.mikhuy.model.Difficulty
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
        "country-dishes-ITA.json" to { json, text -> json.decodeFromString<CountryDishesDto>(text) },
        "dish-ita-carbonara.json" to { json, text -> json.decodeFromString<DishDto>(text) },
        "dish-steps-ita-carbonara.json" to { json, text -> json.decodeFromString<DishStepsDto>(text) },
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

    @Test
    fun aNullOrMissingStreakIsZeroAndTheRestIsKept() {
        val json = golden("settings.json")
        val field = Regex(""",\s*"streakWeeks": 3""")
        assertTrue(field.containsMatchIn(json))
        val cases = mapOf(", \"streakWeeks\": null" to 0, "" to 0, ", \"streakWeeks\": 0" to 0, ", \"streakWeeks\": 3" to 3)
        val original = ApiJson.decodeFromString<SettingsDto>(json).toDomain()
        for ((replacement, weeks) in cases) {
            val settings = ApiJson.decodeFromString<SettingsDto>(json.replace(field, replacement)).toDomain()
            assertEquals(original.copy(stats = original.stats.copy(streakWeeks = weeks)), settings, "case: '$replacement'")
        }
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

    // --- Recipe endpoints ---

    private fun countryDishes(text: String = golden("country-dishes-ITA.json")) = ApiJson.decodeFromString<CountryDishesDto>(text).toDomain()
    private fun carbonara() = ApiJson.decodeFromString<DishDto>(golden("dish-ita-carbonara.json")).toDomain("ITA")

    @Test
    fun countryDishesKeepTheRecipeOrderAndStatuses() {
        val italy = countryDishes()
        assertEquals(CountryState.InProgress, italy.state)
        assertEquals(2, italy.dishesCooked)
        assertEquals(
            listOf("ita-carbonara", "ita-pizza-margherita", "ita-risotto-milanese", "ita-lasagne", "ita-tiramisu"),
            italy.dishes.map { it.id },
        )
        assertEquals(
            listOf(DishStatus.Cooked, DishStatus.NotCooked, DishStatus.Tried, DishStatus.NotCooked, DishStatus.Cooked),
            italy.dishes.map { it.status },
        )
        val risotto = italy.dishes[2]
        assertEquals(42, risotto.bestScore)
        assertEquals(Difficulty.Medium, risotto.difficulty)
        assertEquals(40, risotto.timeMinutes)
        assertNull(risotto.image)
    }

    @Test
    fun anUnknownDifficultyOrStatusDoesNotFail() {
        val text = golden("country-dishes-ITA.json")
            .replace("\"difficulty\": \"Hard\"", "\"difficulty\": \"Extreme\"")
            .replace("\"status\": \"tried\"", "\"status\": \"burnt\"")
            .replace("\"status\": \"cooked\",\n      \"bestScore\": 82", "\"status\": \"new\",\n      \"bestScore\": 82")
        StrictApiJson.decodeFromString<CountryDishesDto>(text)
        val italy = countryDishes(text)
        assertNull(italy.dishes.single { it.id == "ita-lasagne" }.difficulty)
        // Unknown status: from the best score.
        assertEquals(DishStatus.Tried, italy.dishes.single { it.id == "ita-risotto-milanese" }.status)
        assertEquals(DishStatus.Cooked, italy.dishes.single { it.id == "ita-carbonara" }.status)
        // A difficulty in another case is still known.
        val lower = golden("dish-ita-carbonara.json").replace("\"Easy\"", "\"easy\"")
        assertEquals(Difficulty.Easy, ApiJson.decodeFromString<DishDto>(lower).toDomain("ITA").dish.difficulty)
    }

    @Test
    fun dishMapsAmountsAndLabels() {
        val detail = carbonara()
        assertEquals("ITA", detail.dish.countryCode)
        assertEquals(4, detail.dish.servings)
        assertEquals(DishStatus.Cooked, detail.status)
        assertEquals(82, detail.cookedScore)
        val byId = detail.dish.ingredients.associateBy { it.id }
        assertEquals(Amount.Measured(400.0, "g"), byId.getValue("spaghetti").amount)
        assertEquals(Amount.Measured(4.0, ""), byId.getValue("egg-yolks").amount, "a count has no unit")
        assertEquals(Amount.Text("To taste"), byId.getValue("black-pepper").amount)
    }

    @Test
    fun anAmountScalesWithTheServingsAndALabelDoesNot() {
        val dish = carbonara().dish
        fun amounts(servings: Int) = dish.ingredients.associate { it.id to Servings.format(Servings.scale(it.amount, dish.servings, servings)) }
        assertEquals("400 g", amounts(4)["spaghetti"])
        assertEquals("800 g", amounts(8)["spaghetti"])
        assertEquals("200 g", amounts(2)["spaghetti"])
        assertEquals("8", amounts(8)["egg-yolks"])
        assertEquals("2", amounts(2)["egg-yolks"])
        for (servings in listOf(1, 4, 12)) assertEquals("To taste", amounts(servings)["black-pepper"])
    }

    @Test
    fun stepsFindTheirIngredientsByIdInTheDish() {
        val steps = ApiJson.decodeFromString<DishStepsDto>(golden("dish-steps-ita-carbonara.json")).toDomain()
        val dish = carbonara().dish
        assertEquals(listOf("Large pot", "Frying pan", "Bowl", "Grater"), steps.tools)
        assertEquals(5, steps.steps.size)
        assertNull(steps.steps.first().tip)
        assertEquals("Off the heat! Too much heat turns the eggs into scrambled eggs.", steps.steps.last().tip)
        val names = steps.steps[2].ingredientIds.map { id -> dish.ingredients.single { it.id == id }.name }
        assertEquals(listOf("Egg yolks", "Whole egg", "Pecorino romano, grated", "Black pepper"), names)
        assertTrue(steps.steps.all { it.image == null && it.video == null })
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

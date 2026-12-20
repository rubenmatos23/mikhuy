package com.crazyapps.mikhuy.data

import com.crazyapps.mikhuy.config.AppConfig
import com.crazyapps.mikhuy.config.AppPlatform
import com.crazyapps.mikhuy.config.DataMode
import com.crazyapps.mikhuy.data.api.StrictApiJson
import com.crazyapps.mikhuy.data.content.ContentLoader
import com.crazyapps.mikhuy.data.api.dto.AttemptResultDto
import com.crazyapps.mikhuy.data.api.dto.HomeDto
import com.crazyapps.mikhuy.data.api.dto.PassportCountryDto
import com.crazyapps.mikhuy.data.api.dto.PassportDto
import com.crazyapps.mikhuy.data.api.dto.SettingsDto
import com.crazyapps.mikhuy.data.repo.toDomain
import com.crazyapps.mikhuy.data.auth.FakeSecureStore
import com.crazyapps.mikhuy.di.AppContainer
import com.crazyapps.mikhuy.game.ConquestStats
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.DishStatus
import com.crazyapps.mikhuy.model.PlayerLevel
import com.russhwolf.settings.MapSettings
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The local sample API files (composeResources/files/api) must have the contract's shape and agree
 * with the bundled recipes and SampleProgress, so every screen shows the same story.
 */
class LocalApiSamplesTest {

    private val root = File("src/commonMain/composeResources/files/api")
    private fun read(file: String) = File(root, file).readText()

    private val countries = BundledContent.countries
    private val progress = SampleProgress.progress

    private val home = StrictApiJson.decodeFromString<HomeDto>(read("home.json")).toDomain()
    private val settings = StrictApiJson.decodeFromString<SettingsDto>(read("settings.json")).toDomain()
    private val passport = StrictApiJson.decodeFromString<PassportDto>(read("passport.json")).toDomain()

    @Test
    fun homeAgreesWithTheGameRules() {
        assertEquals(countries.map { it.code }.toSet(), home.countries.keys)
        assertEquals(ProgressRules.conquestStats(countries, progress), home.conquest)
        assertEquals(PlayerLevel(progress.chefXp, progress.chefLevel), home.player)
        for (country in countries) {
            val entry = home.countries.getValue(country.code)
            assertEquals(ProgressRules.countryState(country, progress), entry.state, country.code)
            assertEquals(ProgressRules.cookedCount(country, progress), entry.dishesCooked, country.code)
            assertEquals(country.dishes.size, entry.dishesTotal, country.code)
        }
    }

    @Test
    fun everyBundledCountryHasAContinent() {
        for (country in countries) assertTrue(country.continent != null, country.code)
    }

    @Test
    fun passportAgreesWithTheContent() {
        assertEquals(ContinentId.entries.toSet(), passport.continents.map { it.id }.toSet())
        for (continent in passport.continents) {
            val expected = countries.filter { it.continent == continent.id }
            assertEquals(expected.map { it.code }.toSet(), continent.countries.map { it.code }.toSet(), continent.name)
            assertEquals(expected.size, continent.total, continent.name)
            assertEquals(expected.count { home.stateOf(it.code) == CountryState.Conquered }, continent.conquered, continent.name)
            assertEquals(expected.sumOf { ProgressRules.cookedCount(it, progress) }, continent.dishesCooked, continent.name)
            // Countries with progress first, then A–Z.
            val sorted = continent.countries.sortedWith(compareBy({ it.dishesCooked == 0 }, { it.name }))
            assertEquals(sorted, continent.countries, continent.name)
            for (entry in continent.countries) {
                assertEquals(home.countries.getValue(entry.code).state, entry.state)
                assertEquals(countries.first { it.code == entry.code }.name, entry.name)
            }
        }
        assertEquals(settings.passport, passport.summary)
        assertEquals(ConquestStats(passport.summary.conquered, passport.summary.total), home.conquest)
    }

    @Test
    fun everyCountryHasItsDishesFile() {
        for (country in countries) {
            val file = StrictApiJson.decodeFromString<PassportCountryDto>(read("passport/countries/${country.code}.json")).toDomain()
            assertEquals(country.code, file.code)
            assertEquals(country.name, file.name)
            assertEquals(country.continent, file.continent)
            assertEquals(country.dishes.map { it.id }.toSet(), file.dishes.map { it.dishId }.toSet())
            assertEquals(ProgressRules.cookedCount(country, progress), file.dishesCooked)
            for (dish in file.dishes) {
                val score = progress.bestScores[dish.dishId]
                assertEquals(score, dish.bestScore, dish.dishId)
                val status = when {
                    score == null -> DishStatus.NotCooked
                    ProgressRules.isPassing(score) -> DishStatus.Cooked
                    else -> DishStatus.Tried
                }
                assertEquals(status, dish.status, dish.dishId)
                assertEquals(score != null, dish.cookedAt != null, dish.dishId)
                assertEquals(country.dishes.first { it.id == dish.dishId }.name, dish.name)
            }
            assertEquals(file.dishes.sortedBy { it.status.ordinal }, file.dishes, "${country.code}: cooked, tried, not cooked")
        }
    }

    @Test
    fun localItalyIsTheGoldenExample() {
        val golden = File("../docs/api/passport-country-ITA.json").readText()
        assertEquals(
            StrictApiJson.decodeFromString<PassportCountryDto>(golden),
            StrictApiJson.decodeFromString<PassportCountryDto>(read("passport/countries/ITA.json")),
        )
    }

    @Test
    fun settingsStatsComeFromTheSampleScores() {
        val counted = progress.bestScores.values.filter(ProgressRules::isPassing)
        assertEquals(counted.size, settings.stats.dishesCooked)
        assertEquals(counted.average().roundToInt(), settings.stats.averageScore)
        assertEquals(counted.max(), settings.stats.bestScore)
        assertEquals(countries.count { ProgressRules.cookedCount(it, progress) > 0 }, settings.stats.countriesStarted)
        assertEquals(home.player, PlayerLevel(settings.stats.xp, settings.stats.level))
        assertEquals(home.conquest.total, settings.passport.total)
    }

    @Test
    fun theSampleAttemptIsBelowFiftyAndAllowsAReview() {
        val attempt = StrictApiJson.decodeFromString<AttemptResultDto>(read("attempt-result.json")).toDomain()
        assertTrue(attempt.score < ProgressRules.PASSING_SCORE)
        assertTrue(attempt.manualReview.canRequest)
    }

    @Test
    fun theContainerServesEveryScreenInLocalMode(): Unit = runBlocking {
        val container = AppContainer(
            AppPlatform(AppConfig(dataMode = DataMode.Local), MapSettings(), cacheDir = "", FakeSecureStore()),
            localRead = { read(it) },
            game = SampleGameRepository(ContentLoader { File(BundledContent.root, it).readText() }),
        )
        assertEquals(DataMode.Local, container.dataMode)
        assertIs<Loaded.Fresh<*>>(container.home.load())
        assertIs<Loaded.Fresh<*>>(container.settings.load())
        assertIs<Loaded.Fresh<*>>(container.passport.load())
        for (country in countries) assertIs<Loaded.Fresh<*>>(container.passportCountry.load(country.code))
        val attempt = container.attempts.submit("mex-pozole-rojo", ByteArray(0)).valueOrNull!!
        assertIs<Loaded.Fresh<*>>(container.review.request(attempt.attemptId))
    }

    @Test
    fun remoteWithoutABaseUrlStaysRemote() {
        val container = AppContainer(AppPlatform(AppConfig(dataMode = DataMode.Remote), MapSettings(), cacheDir = "", FakeSecureStore()))
        assertEquals(DataMode.Remote, container.dataMode)
    }
}

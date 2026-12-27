package com.crazyapps.mikhuy.data.source

import com.crazyapps.mikhuy.data.GameRepository
import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.dto.HomeDto
import com.crazyapps.mikhuy.data.api.dto.PassportCountryDto
import com.crazyapps.mikhuy.data.api.dto.PassportDto
import com.crazyapps.mikhuy.data.api.dto.SettingsDto
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.DishId
import com.crazyapps.mikhuy.model.PlayerProgress
import kotlin.math.roundToInt
import kotlinx.datetime.LocalDate

/** Local data mode: the best score per dish chosen in the score picker, until the app is closed. */
class LocalScores {
    data class Entry(val score: Int, val date: LocalDate)

    private val best = mutableMapOf<DishId, Entry>()

    val isEmpty: Boolean get() = best.isEmpty()

    fun record(dishId: DishId, score: Int, date: LocalDate) {
        if (score > (best[dishId]?.score ?: -1)) best[dishId] = Entry(score, date)
    }

    /** The entry of [dishId] when it beats [other], its best score so far. */
    fun better(dishId: DishId, other: Int?): Entry? = best[dishId]?.takeIf { it.score > (other ?: -1) }

    fun mergedInto(progress: PlayerProgress): PlayerProgress =
        progress.copy(bestScores = progress.bestScores + best.filter { (id, _) -> better(id, progress.bestScores[id]) != null }.mapValues { it.value.score })
}

/** [game] with the sample progress improved by [scores]. */
class ScoredGameRepository(private val game: GameRepository, private val scores: LocalScores) : GameRepository by game {
    override suspend fun progress(): PlayerProgress = scores.mergedInto(game.progress())
}

/**
 * The sample files of home, settings and passport, brought up to date with [scores] as the backend
 * would. [game] has the progress with those scores ([ScoredGameRepository]).
 */
class LocalProgressSource(
    private val files: JsonSource,
    private val game: GameRepository,
    private val scores: LocalScores,
) : JsonSource {

    override suspend fun get(path: String): String {
        val json = files.get(path)
        if (scores.isEmpty) return json
        return when {
            path == "home" -> ApiJson.encodeToString(home(ApiJson.decodeFromString(json)))
            path == "settings" -> ApiJson.encodeToString(settings(ApiJson.decodeFromString(json)))
            path == "passport" -> ApiJson.encodeToString(passport(ApiJson.decodeFromString(json)))
            path.startsWith("passport/countries/") -> ApiJson.encodeToString(passportCountry(ApiJson.decodeFromString(json)))
            else -> json
        }
    }

    /** Cooked dishes per bundled country. */
    private suspend fun cooked(): Map<CountryCode, Int> {
        val progress = game.progress()
        return game.countries().associate { it.code to ProgressRules.cookedCount(it, progress) }
    }

    private fun conquered(cooked: Int, total: Int) = ProgressRules.stateFromCounts(cooked, total) == CountryState.Conquered

    private suspend fun home(home: HomeDto): HomeDto {
        val cooked = cooked()
        val countries = home.countries.map {
            val count = cooked[it.code] ?: it.dishesCooked
            it.copy(dishesCooked = count, state = stateName(ProgressRules.stateFromCounts(count, it.dishesTotal)))
        }
        val conquered = countries.count { conquered(it.dishesCooked, it.dishesTotal) }
        return home.copy(countries = countries, progress = home.progress.copy(conquered = conquered))
    }

    private suspend fun passport(passport: PassportDto): PassportDto {
        val cooked = cooked()
        val continents = passport.continents.map { continent ->
            val countries = continent.countries.map {
                val count = cooked[it.code] ?: it.dishesCooked
                it.copy(dishesCooked = count, state = stateName(ProgressRules.stateFromCounts(count, it.dishesTotal)))
            }.sortedWith(compareBy({ it.dishesCooked == 0 }, { it.name }))
            continent.copy(
                countries = countries,
                conquered = countries.count { conquered(it.dishesCooked, it.dishesTotal) },
                dishesCooked = countries.sumOf { it.dishesCooked },
            )
        }
        val summary = passport.summary.copy(
            conquered = continents.sumOf { it.conquered },
            dishesCooked = continents.sumOf { it.dishesCooked },
        )
        return passport.copy(summary = summary, continents = continents)
    }

    private fun passportCountry(country: PassportCountryDto): PassportCountryDto {
        val dishes = country.dishes.map { dish ->
            val entry = scores.better(dish.dishId, dish.bestScore) ?: return@map dish
            dish.copy(status = statusName(entry.score), bestScore = entry.score, cookedAt = entry.date.toString())
        }.sortedBy { STATUS_ORDER.indexOf(it.status) }
        return country.copy(dishes = dishes, dishesCooked = dishes.count { it.status == STATUS_ORDER.first() })
    }

    private suspend fun settings(settings: SettingsDto): SettingsDto {
        val progress = game.progress()
        val countries = game.countries()
        val counted = progress.bestScores.values.filter(ProgressRules::isPassing)
        val conquered = countries.count { ProgressRules.countryState(it, progress) == CountryState.Conquered }
        return settings.copy(
            stats = settings.stats.copy(
                dishesCooked = counted.size,
                averageScore = if (counted.isEmpty()) null else counted.average().roundToInt(),
                bestScore = progress.bestScores.values.maxOrNull(),
                countriesStarted = countries.count { ProgressRules.cookedCount(it, progress) > 0 },
            ),
            passport = settings.passport.copy(conquered = conquered, dishesCooked = counted.size),
        )
    }

    private companion object {
        val STATUS_ORDER = listOf("cooked", "tried", "not_cooked")
    }
}

/** Contract text of a dish status, from its best score. */
internal fun statusName(bestScore: Int?): String = when {
    bestScore == null -> "not_cooked"
    ProgressRules.isPassing(bestScore) -> "cooked"
    else -> "tried"
}

/** Contract text of a country state. */
internal fun stateName(state: CountryState): String = when (state) {
    CountryState.Conquered -> "conquered"
    CountryState.InProgress -> "in_progress"
    CountryState.NotStarted, CountryState.Locked -> "not_started"
}

package com.crazyapps.mikhuy.data.content

import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads recipe content laid out as `countries.json` plus one `<CODE>/recipes.json` per country.
 * [read] fetches a file by its relative path; today it reads bundled resources
 * ([bundled]), later it can call the backend with the same paths.
 */
class ContentLoader(private val read: suspend (path: String) -> String) {

    suspend fun countries(): List<Country> = ContentJson.parseIndex(read(INDEX_FILE)).map { code ->
        val country = ContentJson.parseCountry(read("$code/$RECIPES_FILE"))
        check(country.code == code) { "$code/$RECIPES_FILE has code ${country.code}" }
        country
    }

    companion object {
        const val INDEX_FILE = "countries.json"
        const val RECIPES_FILE = "recipes.json"

        /** Folder inside composeResources/files that holds the bundled content. */
        const val BUNDLED_ROOT = "files/content"

        /** Reads the sample content bundled in the app (shared/src/commonMain/composeResources/files/content). */
        val bundled = ContentLoader { path ->
            withContext(Dispatchers.Default) { Res.readBytes("$BUNDLED_ROOT/$path").decodeToString() }
        }
    }
}

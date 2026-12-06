package com.crazyapps.mikhuy.data.source

import com.crazyapps.mikhuy.resources.Res
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Gives the JSON of a GET endpoint by its path relative to the API root, e.g. "home" or "passport/countries/ITA". */
fun interface JsonSource {
    suspend fun get(path: String): String
}

/**
 * The sample JSON bundled in the app, one file per endpoint path:
 * `composeResources/files/api/<path>.json` (e.g. `passport/countries/ITA.json`).
 * [read] gets a file name relative to that folder.
 */
class LocalJsonSource(private val read: suspend (file: String) -> String = bundledRead) : JsonSource {
    override suspend fun get(path: String): String = read("$path.json")

    companion object {
        const val BUNDLED_ROOT = "files/api"

        val bundledRead: suspend (String) -> String = { file ->
            withContext(Dispatchers.Default) { Res.readBytes("$BUNDLED_ROOT/$file").decodeToString() }
        }
    }
}

/** `GET <baseUrl>/<path>`; the base URL, headers and token come from the client (HttpClientFactory). */
class RemoteJsonSource(private val client: HttpClient) : JsonSource {
    override suspend fun get(path: String): String = client.get(path).bodyAsText()
}

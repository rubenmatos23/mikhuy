package com.crazyapps.mikhuy.data.source

import com.crazyapps.mikhuy.data.Loaded
import com.crazyapps.mikhuy.data.toDataError
import kotlin.coroutines.cancellation.CancellationException

/**
 * Loads a GET endpoint from [source] and parses it. With a [cache] (remote mode), a successful answer
 * is saved, and a failed one falls back to the last saved copy (docs/architecture.md, section 1.5).
 * The copy is saved only after it parsed, so a broken answer never replaces a good one.
 */
class EndpointLoader(
    private val source: JsonSource,
    private val cache: JsonCache? = null,
) {
    suspend fun <T> load(path: String, parse: (String) -> T): Loaded<T> {
        val error = try {
            val json = source.get(path)
            val value = parse(json)
            cache?.let { runCatching { it.write(path, json) } }
            return Loaded.Fresh(value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            e.toDataError()
        }
        if (cache == null || !error.allowsCacheFallback) return Loaded.Failed(error)
        val cached = cache.read(path) ?: return Loaded.Failed(error)
        return try {
            Loaded.Stale(parse(cached.json), cached.savedAt, error)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            Loaded.Failed(error)
        }
    }
}

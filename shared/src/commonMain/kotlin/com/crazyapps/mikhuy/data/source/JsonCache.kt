package com.crazyapps.mikhuy.data.source

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.FileSystem
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readLine
import kotlinx.io.readString
import kotlinx.io.writeString

/** A remote answer as it was received. */
data class CachedJson(val json: String, val savedAt: Instant)

/**
 * Last successful remote answer per endpoint path. Stores raw JSON, not DTOs, so a newer app
 * version re-parses it with its own DTOs.
 */
interface JsonCache {
    suspend fun read(path: String): CachedJson?
    suspend fun write(path: String, json: String)

    /** Deletes the copies of all endpoints. */
    suspend fun clear()
}

class InMemoryJsonCache(private val clock: Clock = Clock.System) : JsonCache {
    private val entries = mutableMapOf<String, CachedJson>()
    override suspend fun read(path: String): CachedJson? = entries[path]
    override suspend fun write(path: String, json: String) {
        entries[path] = CachedJson(json, clock.now())
    }
    override suspend fun clear() = entries.clear()
}

/**
 * One file per path in [dir] (the app's cache folder). The first line holds the save time in
 * epoch milliseconds, the rest is the JSON. Writes go to a temp file that is then moved over the old one.
 */
class FileJsonCache(
    private val dir: String,
    private val clock: Clock = Clock.System,
    private val fs: FileSystem = SystemFileSystem,
) : JsonCache {

    private fun fileName(path: String) = path.replace('/', '_') + ".json"

    override suspend fun read(path: String): CachedJson? = withContext(Dispatchers.Default) {
        val file = Path(dir, fileName(path))
        if (!fs.exists(file)) return@withContext null
        runCatching {
            fs.source(file).buffered().use { source ->
                val savedAt = Instant.fromEpochMilliseconds(source.readLine()!!.trim().toLong())
                CachedJson(source.readString(), savedAt)
            }
        }.getOrNull()
    }

    override suspend fun write(path: String, json: String) = withContext(Dispatchers.Default) {
        fs.createDirectories(Path(dir))
        val file = Path(dir, fileName(path))
        val temp = Path(dir, fileName(path) + ".tmp")
        fs.sink(temp).buffered().use { it.writeString("${clock.now().toEpochMilliseconds()}\n$json") }
        fs.atomicMove(temp, file)
    }

    override suspend fun clear() = withContext(Dispatchers.Default) {
        val folder = Path(dir)
        if (!fs.exists(folder)) return@withContext
        fs.list(folder)
            .filter { it.name.endsWith(".json") || it.name.endsWith(".json.tmp") }
            .forEach { fs.delete(it, mustExist = false) }
    }
}

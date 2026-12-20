package com.crazyapps.mikhuy.data.source

import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FileJsonCacheTest {

    private val dir = Path(SystemTemporaryDirectory, "mikhuy-cache-test-${Random.nextLong().toULong()}").toString()
    private val clock = object : Clock {
        override fun now() = Instant.fromEpochMilliseconds(1_765_000_000_000)
    }

    @Test
    fun writesAndReadsBackPerPath() = runTest {
        val cache = FileJsonCache(dir, clock)
        assertNull(cache.read("passport/countries/ITA"))
        cache.write("passport/countries/ITA", "{\n  \"code\": \"ITA\"\n}")
        cache.write("home", "{}")
        assertEquals(CachedJson("{\n  \"code\": \"ITA\"\n}", clock.now()), FileJsonCache(dir, clock).read("passport/countries/ITA"))
        assertEquals("{}", cache.read("home")!!.json)
    }

    @Test
    fun aNewWriteReplacesTheOldCopy() = runTest {
        val cache = FileJsonCache(dir, clock)
        cache.write("home", "1")
        cache.write("home", "2")
        assertEquals("2", cache.read("home")!!.json)
    }

    @Test
    fun clearDeletesEveryCopy() = runTest {
        val cache = FileJsonCache(dir, clock)
        cache.clear() // The folder does not exist yet.
        cache.write("home", "1")
        cache.write("passport/countries/ITA", "2")
        cache.clear()
        assertNull(cache.read("home"))
        assertNull(cache.read("passport/countries/ITA"))
    }
}

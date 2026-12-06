package com.crazyapps.mikhuy.data.source

import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.data.Loaded
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class EndpointLoaderTest {

    private val parse: (String) -> Int = { it.trim().toInt() }

    private class FakeSource(var answer: () -> String) : JsonSource {
        var calls = 0
        override suspend fun get(path: String): String {
            calls++
            return answer()
        }
    }

    @Test
    fun aSuccessIsFreshAndCached() = runTest {
        val cache = InMemoryJsonCache()
        val loaded = EndpointLoader(FakeSource { "7" }, cache).load("home", parse)
        assertEquals(Loaded.Fresh(7), loaded)
        assertEquals("7", cache.read("home")!!.json)
    }

    @Test
    fun offlineFallsBackToTheCachedCopy() = runTest {
        val cache = InMemoryJsonCache()
        val source = FakeSource { "7" }
        val loader = EndpointLoader(source, cache)
        loader.load("home", parse)
        source.answer = { throw IOException("no network") }
        val loaded = loader.load("home", parse)
        assertIs<Loaded.Stale<Int>>(loaded)
        assertEquals(7, loaded.value)
        assertEquals(DataError.Offline, loaded.error)
    }

    @Test
    fun noCacheMeansFailed() = runTest {
        val loaded = EndpointLoader(FakeSource { throw IOException("x") }, InMemoryJsonCache()).load("home", parse)
        assertEquals(Loaded.Failed(DataError.Offline), loaded)
    }

    @Test
    fun aBrokenAnswerFallsBackAndDoesNotReplaceTheCache() = runTest {
        val cache = InMemoryJsonCache()
        val source = FakeSource { "7" }
        val loader = EndpointLoader(source, cache)
        loader.load("home", parse)
        source.answer = { "not a number" }
        assertEquals(7, loader.load("home", parse).valueOrNull)
        assertEquals("7", cache.read("home")!!.json)
    }

    @Test
    fun serverErrorsFallBackButClientErrorsDoNot() = runTest {
        suspend fun loadWith(status: HttpStatusCode): Loaded<Int> {
            val cache = InMemoryJsonCache().apply { write("home", "7") }
            val client = HttpClient(MockEngine { respondError(status) }) { expectSuccess = true }
            return EndpointLoader(RemoteJsonSource(client), cache).load("home", parse)
        }
        assertEquals(7, loadWith(HttpStatusCode.ServiceUnavailable).valueOrNull)
        assertEquals(Loaded.Failed(DataError.Http(404)), loadWith(HttpStatusCode.NotFound))
        assertEquals(Loaded.Failed(DataError.Unauthorized), loadWith(HttpStatusCode.Unauthorized))
    }

    @Test
    fun withoutACacheAFailureIsFailed() = runTest {
        val client = HttpClient(MockEngine { respond("oops", HttpStatusCode.InternalServerError) }) { expectSuccess = true }
        assertEquals(Loaded.Failed(DataError.Http(500)), EndpointLoader(RemoteJsonSource(client)).load("home", parse))
    }
}

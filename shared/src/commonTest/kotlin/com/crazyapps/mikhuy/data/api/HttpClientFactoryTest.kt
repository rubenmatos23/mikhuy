package com.crazyapps.mikhuy.data.api

import com.crazyapps.mikhuy.contract.ContractFixtures
import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.data.Loaded
import com.crazyapps.mikhuy.data.repo.AttemptsRepository
import com.crazyapps.mikhuy.data.repo.HomeRepository
import com.crazyapps.mikhuy.data.repo.PassportCountryRepository
import com.crazyapps.mikhuy.data.repo.ReviewRepository
import com.crazyapps.mikhuy.data.repo.SettingsRepository
import com.crazyapps.mikhuy.data.source.EndpointLoader
import com.crazyapps.mikhuy.data.source.RemoteAttemptsSource
import com.crazyapps.mikhuy.data.source.RemoteJsonSource
import com.crazyapps.mikhuy.data.source.RemoteReviewSource
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.model.ReviewOutcome
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HttpClientFactoryTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun client(
        tokens: AuthTokens = NoAuthTokens,
        logger: ApiLogger? = null,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ) =
        HttpClientFactory.create(
            baseUrl = "https://api.example.test/v1",
            userAgent = "Mikhuy/test",
            tokens = tokens,
            logger = logger,
            engine = MockEngine { request -> requests += request; handler(request) },
            timeZone = { "America/Lima" },
        )

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    @Test
    fun getsHomeFromTheBaseUrlWithTheTimeZone() = runTest {
        val http = client { respond(ContractFixtures.files.getValue("home.json"), headers = jsonHeaders) }
        val home = HomeRepository(EndpointLoader(RemoteJsonSource(http))).load()
        assertEquals(CountryState.Conquered, home.valueOrNull!!.stateOf("PER"))
        val request = requests.single()
        assertEquals("https://api.example.test/v1/home", request.url.toString())
        assertEquals("America/Lima", request.headers[HttpClientFactory.TIME_ZONE_HEADER])
        assertEquals("Mikhuy/test", request.headers[HttpHeaders.UserAgent])
    }

    @Test
    fun passportCountryPathHasTheCode() = runTest {
        val http = client { respond(ContractFixtures.files.getValue("passport-country-ITA.json"), headers = jsonHeaders) }
        val italy = PassportCountryRepository(EndpointLoader(RemoteJsonSource(http))).load("ITA")
        assertEquals("Italy", italy.valueOrNull!!.name)
        assertEquals("https://api.example.test/v1/passport/countries/ITA", requests.single().url.toString())
    }

    @Test
    fun aCountryCodeThatIsNotAlpha3IsRejectedWithoutARequest() = runTest {
        val http = client { respondError(HttpStatusCode.NotFound) }
        assertIs<Loaded.Failed>(PassportCountryRepository(EndpointLoader(RemoteJsonSource(http))).load("../settings"))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun attemptsUploadsAMultipartPhoto() = runTest {
        val http = client { respond(ContractFixtures.files.getValue("attempt-result.json"), headers = jsonHeaders) }
        val result = AttemptsRepository(RemoteAttemptsSource(http)).submit("mex-pozole-rojo", byteArrayOf(1, 2, 3))
        assertEquals(42, result.valueOrNull!!.score)
        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("https://api.example.test/v1/attempts", request.url.toString())
        assertIs<MultiPartFormDataContent>(request.body)
    }

    @Test
    fun reviewRequestedOrAlreadyPending() = runTest {
        var status = HttpStatusCode.Created
        val http = client {
            if (status == HttpStatusCode.Created) respond("""{"reviewId": "rev_0008", "status": "pending"}""", status, jsonHeaders)
            else respondError(status)
        }
        val repo = ReviewRepository(RemoteReviewSource(http))
        assertEquals(Loaded.Fresh(ReviewOutcome.Requested("rev_0008")), repo.request("att_0042"))
        assertEquals("https://api.example.test/v1/attempts/att_0042/review", requests.last().url.toString())
        status = HttpStatusCode.Conflict
        assertEquals(Loaded.Fresh(ReviewOutcome.AlreadyPending), repo.request("att_0042"))
    }

    @Test
    fun aConfiguredTokenIsSentAsBearerOnTheFirstRequest() = runTest {
        val http = client(StaticAuthTokens("abc123")) { respond(ContractFixtures.files.getValue("home.json"), headers = jsonHeaders) }
        assertIs<Loaded.Fresh<*>>(HomeRepository(EndpointLoader(RemoteJsonSource(http))).load())
        assertEquals("Bearer abc123", requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun theTokenIsSentOnEveryRequestIncludingPosts() = runTest {
        val http = client(StaticAuthTokens("abc123")) { respond("{}", headers = jsonHeaders) }
        RemoteJsonSource(http).get("home")
        RemoteJsonSource(http).get("settings")
        AttemptsRepository(RemoteAttemptsSource(http)).submit("mex-pozole-rojo", byteArrayOf(1))
        assertEquals(List(3) { "Bearer abc123" }, requests.map { it.headers[HttpHeaders.Authorization] })
    }

    @Test
    fun aTokenCopiedWithItsKeywordIsCleaned() {
        for (text in listOf("abc123", " abc123\n", "Token abc123", "Bearer abc123", "token  abc123")) {
            assertEquals("abc123", normalizeApiToken(text), text)
        }
        assertEquals("", normalizeApiToken("  "))
    }

    @Test
    fun onlyTheLastFourCharactersOfATokenShow() {
        assertEquals("****cdef", maskedToken("0123456789abcdef"))
        assertEquals("****", maskedToken("abc123"))
        assertEquals("authorization: ****cdef\nx", "authorization: 0123456789abcdef\nx".withMaskedAuthorization())
    }

    @Test
    fun withoutATokenNoAuthorizationHeaderIsSent() = runTest {
        val http = client { respond(ContractFixtures.files.getValue("home.json"), headers = jsonHeaders) }
        HomeRepository(EndpointLoader(RemoteJsonSource(http))).load()
        assertNull(requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun aRefusedStaticTokenIsUnauthorizedWithoutRetrying() = runTest {
        val http = client(StaticAuthTokens("wrong")) {
            respondError(HttpStatusCode.Unauthorized, headers = headersOf(HttpHeaders.WWWAuthenticate, "Bearer realm=\"api\""))
        }
        val home = HomeRepository(EndpointLoader(RemoteJsonSource(http))).load()
        assertEquals(Loaded.Failed(DataError.Unauthorized), home)
        assertEquals(1, requests.size)
    }

    @Test
    fun debugLoggingShowsTheExchangeButNotTheToken() = runTest {
        val lines = mutableListOf<String>()
        val http = client(StaticAuthTokens("secret-token"), logger = { lines += it }) {
            respond(ContractFixtures.files.getValue("settings.json"), headers = jsonHeaders)
        }
        assertIs<Loaded.Fresh<*>>(SettingsRepository(EndpointLoader(RemoteJsonSource(http))).load())
        val log = lines.joinToString("\n")
        assertTrue("--> GET https://api.example.test/v1/settings" in log, log)
        assertTrue(Regex("""<-- 200 OK https://api.example.test/v1/settings \(\d+ms""").containsMatchIn(log), log)
        assertTrue("\"displayName\"" in log, log)
        assertTrue("secret-token" !in log, log)
        assertTrue("Authorization: Bearer ****oken" in log, log)
        assertEquals("Bearer secret-token", requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun longBodiesAreTruncatedInTheLog() = runTest {
        val lines = mutableListOf<String>()
        val http = client(logger = { lines += it }) { respond("x".repeat(10_000), headers = jsonHeaders) }
        RemoteJsonSource(http).get("home")
        assertTrue(lines.all { it.length <= ApiLogger.MAX_MESSAGE_CHARS + 40 }, lines.maxOf { it.length }.toString())
        assertTrue(lines.any { "<-- 200 OK" in it && "[truncated, " in it },lines.joinToString(" | ") { it.take(120) })
    }

    @Test
    fun aParseFailureIsLoggedWithThePathAndTheField() = runTest {
        val lines = mutableListOf<String>()
        val http = client { respond("""{"profile": {}}""", headers = jsonHeaders) }
        val loaded = SettingsRepository(EndpointLoader(RemoteJsonSource(http), logger = { lines += it })).load()
        assertIs<DataError.Parse>((loaded as Loaded.Failed).error)
        val line = lines.single()
        assertTrue(line.startsWith("GET settings failed: Parse"), line)
        assertTrue("displayName" in line || "Field" in line, line)
    }
}

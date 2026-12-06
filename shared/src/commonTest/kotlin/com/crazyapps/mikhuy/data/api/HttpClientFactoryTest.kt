package com.crazyapps.mikhuy.data.api

import com.crazyapps.mikhuy.contract.ContractFixtures
import com.crazyapps.mikhuy.data.Loaded
import com.crazyapps.mikhuy.data.repo.AttemptsRepository
import com.crazyapps.mikhuy.data.repo.HomeRepository
import com.crazyapps.mikhuy.data.repo.PassportCountryRepository
import com.crazyapps.mikhuy.data.repo.ReviewRepository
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
import kotlin.test.assertTrue

class HttpClientFactoryTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun client(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        HttpClientFactory.create(
            baseUrl = "https://api.example.test/v1",
            userAgent = "Mikhuy/test",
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
}

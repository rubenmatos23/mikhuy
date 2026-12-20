package com.crazyapps.mikhuy.data.auth

import com.crazyapps.mikhuy.config.AppConfig
import com.crazyapps.mikhuy.config.AppPlatform
import com.crazyapps.mikhuy.config.DataMode
import com.crazyapps.mikhuy.contract.ContractFixtures
import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.data.Loaded
import com.crazyapps.mikhuy.data.api.StaticAuthTokens
import com.crazyapps.mikhuy.data.source.FileJsonCache
import com.crazyapps.mikhuy.di.AppContainer
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.SignInProvider
import com.russhwolf.settings.MapSettings
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory

class FakeSecureStore(var value: String? = null) : SecureStore {
    override fun read(): String? = value
    override fun write(value: String?) {
        this.value = value
    }
}

/** docs/api/AUTH.md, "How the app handles tokens", against a backend with rotating refresh tokens. */
@OptIn(ExperimentalCoroutinesApi::class)
class AuthSessionTest {

    private val cacheDir = Path(SystemTemporaryDirectory, "mikhuy-auth-${Random.nextLong().toULong()}").toString()
    private val settings = MapSettings()
    private val store = FakeSecureStore()
    private val requests = mutableListOf<HttpRequestData>()
    private val log = mutableListOf<String>()

    // The backend: which tokens it accepts now.
    private var validAccess = "access-token-1"
    private var validRefresh = "refresh-token-1"
    private var issued = 1
    private var offline = false
    private var authOffline = false

    /** Status of `/auth` endpoints instead of their normal answer. */
    private var authStatus: HttpStatusCode? = null

    /** When set, `/auth/refresh` waits for it. */
    private var refreshGate: CompletableDeferred<Unit>? = null
    private val refreshStarted = CompletableDeferred<Unit>()

    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    private fun count(path: String) = requests.count { it.url.encodedPath == "/v1/$path" }
    private fun HttpRequestData.text() = (body as TextContent).text

    private fun MockRequestHandleScope.newSession(): HttpResponseData {
        issued++
        validAccess = "access-token-$issued"
        validRefresh = "refresh-token-$issued"
        return respond(
            ContractFixtures.files.getValue("auth-session.json")
                .replace("eyJhbGciOiJIUzI1NiJ9.access.example", validAccess)
                .replace("eyJhbGciOiJIUzI1NiJ9.refresh.example", validRefresh),
            headers = json,
        )
    }

    private val engine = MockEngine { request ->
        requests += request
        val path = request.url.encodedPath.removePrefix("/v1/")
        if (offline || (authOffline && path.startsWith("auth/"))) throw IOException("no network")
        val forced = authStatus
        when {
            path.startsWith("auth/") && forced != null -> respondError(forced)
            path == "auth/google" ->
                if ("google-id-token" in request.text()) newSession() else respondError(HttpStatusCode.Unauthorized)
            path == "auth/refresh" -> {
                refreshStarted.complete(Unit)
                refreshGate?.await()
                if ("\"$validRefresh\"" in request.text()) newSession()
                else respond("""{"version":1,"error":"session_expired"}""", HttpStatusCode.Unauthorized, json)
            }
            path == "auth/logout" -> respond("", HttpStatusCode.NoContent)
            request.headers[HttpHeaders.Authorization] != "Bearer $validAccess" ->
                respondError(HttpStatusCode.Unauthorized, headers = headersOf(HttpHeaders.WWWAuthenticate, "Bearer realm=\"api\""))
            else -> respond(ContractFixtures.files.getValue("$path.json"), headers = json)
        }
    }

    private fun container(token: String = "", clientId: String = "web-client", mode: DataMode? = null, debug: Boolean = true) =
        AppContainer(
            AppPlatform(
                AppConfig(mode, "https://api.example.test/v1/", token, clientId, debugTools = debug),
                settings,
                cacheDir,
                store,
            ),
            engine = engine,
            localRead = { error("the bundled sample must not be read") },
            apiLogger = { log += it },
        )

    /** A container whose player signed in earlier. */
    private fun signedIn(): AppContainer {
        store.value = """{"accessToken":"$validAccess","refreshToken":"$validRefresh"}"""
        return container()
    }

    private fun TestScope.expirations(app: AppContainer): List<Unit> = mutableListOf<Unit>().also { seen ->
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { app.auth!!.sessionExpired.collect { seen += it } }
    }

    private suspend fun cachedHome() = FileJsonCache(cacheDir).read("home")

    // --- 401 ---

    @Test
    fun a401RefreshesOnceThenRetries() = runTest {
        val app = signedIn()
        val expirations = expirations(app)
        app.settings.load()
        validAccess = "another"

        assertIs<Loaded.Fresh<*>>(app.home.load())

        assertEquals(listOf("settings", "home", "auth/refresh", "home"), requests.map { it.url.encodedPath.removePrefix("/v1/") })
        assertNull(requests[2].headers[HttpHeaders.Authorization], "the refresh call must not use the bearer auth")
        assertEquals("Bearer access-token-2", requests[3].headers[HttpHeaders.Authorization])
        assertEquals("""{"accessToken":"access-token-2","refreshToken":"refresh-token-2"}""", store.value)
        assertNotNull(FileJsonCache(cacheDir).read("settings"), "the cache stays")
        assertEquals(0, expirations.size)
        // The next call uses the new token directly, also after a restart.
        assertIs<Loaded.Fresh<*>>(app.home.load())
        assertIs<Loaded.Fresh<*>>(container().home.load())
        assertEquals(1, count("auth/refresh"))
    }

    @Test
    fun simultaneousCallsShareOneRefresh() = runTest {
        val app = signedIn()
        validAccess = "another"
        refreshGate = CompletableDeferred()
        val calls = listOf(
            async { app.home.load() },
            async { app.settings.load() },
            async { app.passport.load() },
            async { app.home.load() },
        )
        refreshStarted.await()
        testScheduler.runCurrent()
        refreshGate!!.complete(Unit)
        calls.awaitAll().forEach { assertIs<Loaded.Fresh<*>>(it) }
        assertEquals(1, count("auth/refresh"))
    }

    @Test
    fun aRefusedRefreshSignsOutAndKeepsDeviceData() = runTest {
        val app = signedIn()
        val expirations = expirations(app)
        app.home.load()
        assertNotNull(cachedHome())
        app.deviceStore.lastContinent = ContinentId.Europe
        app.deviceStore.cookingRemindersOverride = false
        validAccess = "another"
        validRefresh = "revoked"

        val results = listOf(async { app.home.load() }, async { app.settings.load() }).awaitAll()

        results.forEach { assertEquals(Loaded.Failed(DataError.Unauthorized), it) }
        assertEquals(1, count("auth/refresh"), "the second call finds the session over")
        assertEquals(1, expirations.size)
        assertFalse(app.auth!!.isSignedIn)
        assertNull(store.value)
        assertNull(cachedHome())
        assertEquals(ContinentId.Europe, app.deviceStore.lastContinent)
        assertEquals(false, app.deviceStore.cookingRemindersOverride)
    }

    // --- Offline ---

    @Test
    fun offlineKeepsTheTokensAndShowsCachedData() = runTest {
        val app = signedIn()
        val expirations = expirations(app)
        app.home.load()
        val saved = store.value

        offline = true
        assertEquals(DataError.Offline, assertIs<Loaded.Stale<*>>(app.home.load()).error)
        // The access token has expired and the connection drops before the refresh.
        offline = false
        authOffline = true
        validAccess = "another"
        assertEquals(DataError.Offline, assertIs<Loaded.Stale<*>>(app.home.load()).error)

        assertEquals(saved, store.value)
        assertTrue(app.auth!!.isSignedIn)
        assertEquals(0, expirations.size)
        // Back online.
        authOffline = false
        assertIs<Loaded.Fresh<*>>(app.home.load())
    }

    @Test
    fun aFailingBackendDoesNotSignOut() = runTest {
        val app = signedIn()
        app.home.load()
        val saved = store.value
        validAccess = "another"
        for (status in listOf(HttpStatusCode.ServiceUnavailable, HttpStatusCode.TooManyRequests)) {
            authStatus = status
            assertNull((app.home.load() as? Loaded.Fresh<*>))
            assertEquals(saved, store.value)
        }
        assertNotNull(cachedHome())
    }

    @Test
    fun closingAScreenDuringARefreshKeepsTheNewTokens() = runTest {
        val app = signedIn()
        validAccess = "another"
        refreshGate = CompletableDeferred()
        val call = launch { app.home.load() }
        refreshStarted.await()
        val closing = launch { call.cancelAndJoin() }
        testScheduler.runCurrent()
        refreshGate!!.complete(Unit)
        closing.join()
        assertTrue("refresh-token-2" in store.value.orEmpty(), store.value)
        assertIs<Loaded.Fresh<*>>(app.home.load())
    }

    // --- Signing in and out ---

    @Test
    fun signingInStoresTheSessionAndTheNextCallUsesIt() = runTest {
        val app = container()
        assertFalse(app.auth!!.isSignedIn)
        app.home.load()
        assertNull(requests.single().headers[HttpHeaders.Authorization])

        assertTrue(app.auth.signInWithGoogle("google-id-token"))

        assertEquals("""{"idToken":"google-id-token"}""", requests.last().text())
        assertTrue(app.auth.isSignedIn)
        assertEquals(SignInProvider.Google, app.auth.lastProvider)
        assertIs<Loaded.Fresh<*>>(app.home.load())
        assertTrue(container().auth!!.isSignedIn)
    }

    @Test
    fun aFailedSignInChangesNothing() = runTest {
        val app = container()
        assertFalse(app.auth!!.signInWithGoogle("refused"))
        offline = true
        assertFalse(app.auth.signInWithGoogle("google-id-token"))
        assertNull(store.value)
        assertNull(app.auth.lastProvider)
    }

    @Test
    fun signingOutRevokesTheTokenAndDeletesTheSession() = runTest {
        val app = signedIn()
        val expirations = expirations(app)
        app.home.load()
        app.deviceStore.lastContinent = ContinentId.Asia
        app.auth!!.logout()
        assertEquals("""{"refreshToken":"refresh-token-1"}""", requests.last().text())
        assertEquals("/v1/auth/logout", requests.last().url.encodedPath)
        assertNull(store.value)
        assertNull(cachedHome())
        assertEquals(ContinentId.Asia, app.deviceStore.lastContinent)
        assertEquals(0, expirations.size)
    }

    @Test
    fun signingOutWorksOffline() = runTest {
        val app = signedIn()
        offline = true
        app.auth!!.logout()
        assertNull(store.value)
        assertFalse(container().auth!!.isSignedIn)
    }

    @Test
    fun aRefreshThatEndsAfterSigningOutDoesNotSignInAgain() = runTest {
        val app = signedIn()
        validAccess = "another"
        refreshGate = CompletableDeferred()
        val call = async { app.home.load() }
        refreshStarted.await()
        app.auth!!.logout()
        refreshGate!!.complete(Unit)
        assertIs<Loaded.Failed>(call.await())
        assertNull(store.value)
        assertTrue("refresh-token-2" in requests.last { it.url.encodedPath.endsWith("logout") }.text())
    }

    @Test
    fun anUnreadableStoreIsSignedOut() {
        store.value = "not json"
        assertFalse(container().auth!!.isSignedIn)
        assertFalse(log.any { "not json" in it })
    }

    // --- Configuration and logs ---

    @Test
    fun aDebugTokenIsUsedInsteadOfTheSession() = runTest {
        signedIn()
        settings.putString("debug.apiToken", "fedcba9876543210")
        val app = container()
        assertNull(app.auth)
        assertIs<StaticAuthTokens>(app.authTokens)
        app.home.load()
        assertEquals("Bearer fedcba9876543210", requests.single().headers[HttpHeaders.Authorization])
        assertEquals(0, count("auth/refresh"))
        // Release builds do not read it; clearing it brings the session back.
        assertTrue(container(debug = false).auth!!.isSignedIn)
        app.changeDebugToken(null)
        assertTrue(container().auth!!.isSignedIn)
    }

    @Test
    fun withoutAClientIdThereIsNoLogin() {
        val app = container(clientId = "")
        assertEquals(DataMode.Local, app.dataMode)
        assertNull(app.auth)
        assertNotNull(container(clientId = "", mode = DataMode.Remote).auth)
        assertNull(container(mode = DataMode.Local).auth)
    }

    @Test
    fun tokensNeverShowInTheLog() = runTest {
        val app = container()
        app.auth!!.signInWithGoogle("google-id-token")
        validAccess = "another"
        app.home.load()
        app.auth.logout()
        val text = log.joinToString("\n")
        assertTrue("auth/refresh" in text && "\"accessToken\"" in text, "the exchange is logged: $text")
        for (secret in listOf("google-id-token", "access-token-2", "access-token-3", "refresh-token-2", "refresh-token-3")) {
            assertFalse(secret in text, "$secret in $text")
        }
    }
}

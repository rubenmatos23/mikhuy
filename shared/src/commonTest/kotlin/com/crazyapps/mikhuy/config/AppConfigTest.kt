package com.crazyapps.mikhuy.config

import com.crazyapps.mikhuy.data.api.StaticAuthTokens
import com.crazyapps.mikhuy.data.auth.FakeSecureStore
import com.crazyapps.mikhuy.di.AppContainer
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.test.runTest

class AppConfigTest {

    @Test
    fun anExplicitDataModeWins() {
        assertEquals(DataMode.Local, DataMode.resolve(DataMode.parse("local"), apiToken = "abc"))
        assertEquals(DataMode.Remote, DataMode.resolve(DataMode.parse("Remote"), apiToken = ""))
    }

    @Test
    fun withoutADataModeATokenMeansRemote() {
        assertEquals(DataMode.Remote, DataMode.resolve(DataMode.parse(""), apiToken = "abc"))
        assertEquals(DataMode.Remote, DataMode.resolve(DataMode.parse(null), apiToken = "abc"))
        assertEquals(DataMode.Local, DataMode.resolve(null, apiToken = " "))
    }

    @Test
    fun signInNeedsAClientIdAndABackend() {
        val url = "https://api.example.test/v1/"
        assertEquals(true, AppConfig(apiBaseUrl = url, googleWebClientId = "id").canSignIn)
        assertFalse(AppConfig(apiBaseUrl = url).canSignIn)
        assertFalse(AppConfig(googleWebClientId = "id").canSignIn, "release builds have no URL yet")
        assertEquals(DataMode.Remote, DataMode.resolve(null, apiToken = "", canSignIn = true))
        assertEquals(DataMode.Local, DataMode.resolve(DataMode.Local, apiToken = "", canSignIn = true))
    }

    @Test
    fun theTokenIsNotPrinted() {
        val text = AppConfig(apiToken = "secret-token").toString()
        assertFalse("secret-token" in text, text)
    }

    private fun container(token: String) = AppContainer(
        AppPlatform(
            AppConfig(DataMode.Remote, apiBaseUrl = "https://api.example.test/v1/", apiToken = token),
            MapSettings(),
            cacheDir = "unused",
            secureStore = FakeSecureStore(),
        ),
    )

    @Test
    fun theContainerUsesTheConfiguredToken() = runTest {
        val tokens = container(" abc123 ").authTokens
        assertIs<StaticAuthTokens>(tokens)
        assertEquals("abc123", tokens.current().accessToken)
        assertNull(tokens.refresh())
    }

    @Test
    fun withoutATokenTheContainerUsesTheSession() = runTest {
        val container = container("")
        assertSame<Any?>(container.auth, container.authTokens)
        assertNull(container.authTokens.current())
    }
}

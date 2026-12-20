package com.crazyapps.mikhuy.config

import com.crazyapps.mikhuy.data.api.NoAuthTokens
import com.crazyapps.mikhuy.data.api.StaticAuthTokens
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
    fun theTokenIsNotPrinted() {
        val text = AppConfig(apiToken = "secret-token").toString()
        assertFalse("secret-token" in text, text)
    }

    private fun container(token: String) = AppContainer(
        AppPlatform(
            AppConfig(DataMode.Remote, apiBaseUrl = "https://api.example.test/v1/", apiToken = token),
            MapSettings(),
            cacheDir = "unused",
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
    fun withoutATokenTheContainerSendsNone() {
        assertSame(NoAuthTokens, container("").authTokens)
    }
}

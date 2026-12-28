package com.crazyapps.mikhuy.ui.settings

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import com.crazyapps.mikhuy.contract.ContractFixtures
import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.dto.SettingsDto
import com.crazyapps.mikhuy.data.repo.toDomain
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole settings screen, from the JSON answer to the flame on the profile card. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w900dp-h420dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StreakPillTest {

    /** runComposeUiTest starts a ComponentActivity, which the library's manifest does not declare. */
    @Before
    fun registerTheActivity() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
    }

    @Test
    fun nullShowsTheFlameWithoutAStreak() = assertFlame("\"streakWeeks\": null", "No active streak")

    @Test
    fun missingShowsTheFlameWithoutAStreak() = assertFlame("\"unknownField\": 1", "No active streak")

    @Test
    fun zeroShowsTheFlameWithoutAStreak() = assertFlame("\"streakWeeks\": 0", "No active streak")

    @Test
    fun threeShowsTheFlameWithTheStreak() = assertFlame("\"streakWeeks\": 3", "3 week streak", colored = true)

    private fun assertFlame(field: String, description: String, colored: Boolean = false) = runComposeUiTest {
        val json = ContractFixtures.files.getValue("settings.json").replace("\"streakWeeks\": 3", field)
        val data = ApiJson.decodeFromString<SettingsDto>(json).toDomain()
        setContent {
            MikhuyTheme {
                SettingsScreen(SettingsUiState.Ready(data), "1.0", {}, {}, {}, {})
            }
        }
        val pill = onNodeWithContentDescription(description, useUnmergedTree = true)
        pill.assertIsDisplayed()

        // The node starts at the 24 dp flame, centred vertically. Compare its body with the empty corner above it.
        val image = pill.captureToImage()
        val pixels = image.toPixelMap()
        val dp = density.density
        val flame = pixels[(8 * dp).toInt(), (image.height / 2 + 4 * dp).toInt()]
        val background = pixels[1, (image.height / 2 - 11 * dp).toInt()]
        assertTrue(abs(flame.red - background.red) > 0.1f, "no flame drawn: $flame on $background")
        assertEquals(colored, flame.red - flame.blue > 0.3f, "flame color: $flame")
    }
}

package com.crazyapps.mikhuy.ui.photo

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.model.RetakeReason
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** On the frame of the mockups, 844 x 390 dp. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w844dp-h390dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoScreenUiTest {

    /** runComposeUiTest starts a ComponentActivity, which the library's manifest does not declare. */
    @Before
    fun registerTheActivity() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
    }

    private val photo = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).toDishPhoto(0)
    private val taps = mutableListOf<String>()

    private class FakeCamera(status: CameraStatus) : DishCamera {
        override var status by mutableStateOf(status)
        var shots = 0
        var settings = 0
        override fun takePhoto() { shots++ }
        override fun openSettings() { settings++ }

        @Composable
        override fun Viewfinder(modifier: Modifier) = Unit
    }

    private fun ComposeUiTest.show(step: PhotoStep) = setContent {
        MikhuyTheme {
            PhotoScreen(step, "Pozole rojo", onPhoto = {}, onUsePhoto = { taps += "use" }, onRetake = { taps += "retake" }, onClose = { taps += "close" })
        }
    }

    private fun ComposeUiTest.button(text: String) = onNode(hasText(text) and hasClickAction())

    @Test
    fun theCameraShowsTheDishNameAndOneShutter() = runComposeUiTest {
        val camera = FakeCamera(CameraStatus.Starting)
        setContent { MikhuyTheme { CameraStep(camera, "Pozole rojo") {} } }
        onNodeWithText("Pozole rojo").assertIsDisplayed()
        val shutter = onNodeWithContentDescription("Take the photo")
        shutter.assertIsNotEnabled()
        camera.status = CameraStatus.Ready
        waitForIdle()
        shutter.assertIsDisplayed().performClick()
        camera.status = CameraStatus.TakingPhoto
        waitForIdle()
        shutter.assertIsNotEnabled()
        assertEquals(1, camera.shots)
    }

    @Test
    fun aDeniedPermissionLinksToTheSettings() = runComposeUiTest {
        val camera = FakeCamera(CameraStatus.PermissionDenied)
        setContent { MikhuyTheme { CameraStep(camera, "Pozole rojo") {} } }
        onNodeWithText(CameraDeniedMessage.body).assertIsDisplayed()
        button("Open settings").assertIsDisplayed().performClick()
        assertEquals(1, camera.settings)
    }

    @Test
    fun thePreviewOffersUsePhotoAndRetake() = runComposeUiTest {
        show(PhotoStep.Preview(photo))
        button("Use photo").assertIsDisplayed().performClick()
        button("Retake").assertIsDisplayed().performClick()
        assertEquals(listOf("use", "retake"), taps)
    }

    @Test
    fun whileJudgingTheButtonIsDisabled() = runComposeUiTest {
        show(PhotoStep.Judging(photo))
        onNodeWithText("Judging your dish").assertIsDisplayed()
        button("Use photo").assertIsNotEnabled()
        onNodeWithText("Retake").assertDoesNotExist()
        onNodeWithContentDescription("Close photo").assertDoesNotExist()
    }

    @Test
    fun everyProblemHasItsMessageAndButton() {
        val cases = RetakeReason.entries.map { Triple(PhotoStep.Retake(it), retakeMessage(it, "Pozole rojo"), "Back to camera") } +
            listOf(DataError.Offline, DataError.Timeout, DataError.Http(503))
                .map { Triple(PhotoStep.NotSent(photo, it), notSentMessage(it), "Try again") } +
            Triple(PhotoStep.ScoringLimit, ScoringLimitMessage, "OK") +
            Triple(PhotoStep.RetakeLimit, RetakeLimitMessage, "OK")
        assertEquals("each its own", cases.size, cases.map { it.second }.toSet().size)
        for ((step, message, action) in cases) runComposeUiTest {
            show(step)
            onNodeWithText(message.title).assertIsDisplayed()
            onNodeWithText(message.body).assertIsDisplayed()
            button(action).assertIsDisplayed().assertIsEnabled()
            assertFalse("score" in message.title.lowercase() && step is PhotoStep.Retake)
        }
    }

    @Test
    fun aPhotoIsTurnedUprightAndResized() {
        val shot = Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888)
        for ((rotation, size) in listOf(0 to (1600 to 1200), 180 to (1600 to 1200), 90 to (1200 to 1600))) {
            val jpeg = shot.toDishPhoto(rotation).jpeg
            assertEquals(0xFF.toByte() to 0xD8.toByte(), jpeg[0] to jpeg[1])
            val decoded = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
            assertEquals("$rotation", size, decoded.width to decoded.height)
        }
    }
}

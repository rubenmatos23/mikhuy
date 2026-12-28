package com.crazyapps.mikhuy.ui.score

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import com.crazyapps.mikhuy.model.Difficulty
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.ui.cooking.CookFinishPage
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w900dp-h420dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PassingScoreUiTest {

    /** runComposeUiTest starts a ComponentActivity, which the library's manifest does not declare. */
    @Before
    fun registerTheActivity() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
    }

    private val dish = Dish("ita-carbonara", "ITA", "Carbonara", Difficulty.Easy, 25, 4, "About it.", "Its history.", emptyList())

    @Test
    fun theMessageShowsTheScoreOfTheAttempt() = runComposeUiTest {
        setContent { MikhuyTheme { ScoreMessage(score = 82, isNewBest = false) } }
        onNodeWithText("You scored 82!").assertIsDisplayed()
    }

    @Test
    fun takePhotoIsDisabledWhileAnAttemptIsOnItsWay() {
        for (sending in listOf(true, false)) runComposeUiTest {
            setContent {
                MikhuyTheme {
                    CookFinishPage(
                        dish, "Italy", cookedScore = null, cooked = 2, total = 5,
                        steps = DishSteps(dish.id, emptyList(), "Serve it.", emptyList()),
                        onBackToSteps = {}, onTakePhoto = {}, canTakePhoto = !sending,
                    )
                }
            }
            val button = onNode(hasText("Take photo") and hasClickAction())
            if (sending) button.assertIsNotEnabled() else button.assertIsEnabled()
        }
    }
}

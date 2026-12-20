package com.crazyapps.mikhuy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.crazyapps.mikhuy.resources.Res
import com.crazyapps.mikhuy.resources.fredoka_bold
import com.crazyapps.mikhuy.resources.fredoka_semibold
import com.crazyapps.mikhuy.resources.nunito_bold
import com.crazyapps.mikhuy.resources.nunito_extrabold
import com.crazyapps.mikhuy.resources.nunito_semibold
import org.jetbrains.compose.resources.Font

/** Text styles taken from the mockups (sizes in sp = px at 1 px = 1 dp). */
@Immutable
class MikhuyTextStyles(fredoka: FontFamily, nunito: FontFamily) {
    // Fredoka: logo, titles, buttons, badges
    val logo = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 21.sp, letterSpacing = 0.3.sp)
    val splashLogo = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 64.sp, lineHeight = 64.sp, letterSpacing = 0.5.sp)
    val panelTitle = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 1.1.em)
    val screenTitle = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 1.1.em)
    val sectionTitle = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, letterSpacing = 0.6.sp)
    val badge = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
    val statusEmphasis = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    val button = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    val primaryButton = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    val zoomButton = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.SemiBold, fontSize = 22.sp)
    val stepperButton = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
    val placeholderTitle = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    // Cooking mode (CookPrep / CookStep / CookFinish)
    val cookTitle = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 1.15.em)
    val cardTitle = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    val finishTitle = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 1.1.em)
    val cookButton = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    // Settings and passport (v3)
    val profileName = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    val avatarInitials = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    val streak = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 21.sp)
    val dishStatusScore = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    val statTile = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    val dialogTitle = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 1.15.em)
    val continentTitle = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    val cardStatus = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    val settingsSection = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    val cookButtonSecondary = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)

    // Login (v4)
    val loginLogo = TextStyle(fontFamily = fredoka, fontWeight = FontWeight.Bold, fontSize = 56.sp, lineHeight = 56.sp, letterSpacing = 0.5.sp)

    // Nunito: everything else
    val tagline = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    val body = TextStyle(fontFamily = nunito, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 1.45.em)
    val ingredient = TextStyle(fontFamily = nunito, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    val ingredientAmount = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    val dishName = TextStyle(fontFamily = nunito, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
    val statValue = TextStyle(fontFamily = nunito, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
    val stepperValue = TextStyle(fontFamily = nunito, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
    val chip = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 11.sp)
    val statLabel = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 11.sp)
    val settingsRow = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    val dialogBody = TextStyle(fontFamily = nunito, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 1.45.em)
    val dialogNote = TextStyle(fontFamily = nunito, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 1.35.em)
    val statusLine = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    val cardDishName = TextStyle(fontFamily = nunito, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, lineHeight = 1.25.em)
    val settingsValue = TextStyle(fontFamily = nunito, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    val dishStatus = TextStyle(fontFamily = nunito, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
    val label = TextStyle(fontFamily = nunito, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
    val labelSmall = TextStyle(fontFamily = nunito, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
    // Cooking mode
    val cookStatus = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    val checkAmount = TextStyle(fontFamily = nunito, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
    val instruction = TextStyle(fontFamily = nunito, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
    val stepText = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 1.4.em)
    val tip = TextStyle(fontFamily = nunito, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 1.4.em)
    val stepIngredient = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    val stepAmount = TextStyle(fontFamily = nunito, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
    val finishBody = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 1.45.em)
    val loginReason = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    val loginNotice = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 1.4.em)
    val loginTerms = TextStyle(fontFamily = nunito, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 1.45.em)
    val finishDots = TextStyle(fontFamily = nunito, fontWeight = FontWeight.Bold, fontSize = 13.sp)
}

private val LocalTextStyles = staticCompositionLocalOf<MikhuyTextStyles> {
    error("MikhuyTheme is missing")
}

object MikhuyTheme {
    val text: MikhuyTextStyles
        @Composable get() = LocalTextStyles.current
}

@Composable
fun MikhuyTheme(content: @Composable () -> Unit) {
    val fredoka = FontFamily(
        Font(Res.font.fredoka_semibold, FontWeight.SemiBold),
        Font(Res.font.fredoka_bold, FontWeight.Bold),
    )
    val nunito = FontFamily(
        Font(Res.font.nunito_semibold, FontWeight.SemiBold),
        Font(Res.font.nunito_bold, FontWeight.Bold),
        Font(Res.font.nunito_extrabold, FontWeight.ExtraBold),
    )
    val styles = remember(fredoka, nunito) { MikhuyTextStyles(fredoka, nunito) }
    val typography = remember(styles) {
        Typography(
            displayLarge = styles.splashLogo,
            headlineSmall = styles.screenTitle,
            titleLarge = styles.panelTitle,
            titleMedium = styles.dishName,
            titleSmall = styles.sectionTitle,
            bodyLarge = styles.body,
            bodyMedium = styles.body,
            bodySmall = styles.label,
            labelLarge = styles.button,
            labelMedium = styles.label,
            labelSmall = styles.labelSmall,
        )
    }
    CompositionLocalProvider(LocalTextStyles provides styles) {
        MaterialTheme(colorScheme = MikhuyColorScheme, typography = typography, content = content)
    }
}

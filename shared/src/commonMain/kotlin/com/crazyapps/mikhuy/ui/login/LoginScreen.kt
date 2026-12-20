package com.crazyapps.mikhuy.ui.login

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crazyapps.mikhuy.model.SignInProvider
import com.crazyapps.mikhuy.ui.SignInStatus
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

// Placeholders: the texts are not written yet (docs/design/README.md, "Open decisions").
private const val TERMS_URL = "https://example.com/mikhuy/terms"
private const val PRIVACY_URL = "https://example.com/mikhuy/privacy"

/** Login.dc.html, or LoginExpired.dc.html when [expired] (v4). Full screen, no bars. */
@Composable
fun LoginScreen(
    expired: Boolean,
    /** Gets the "Last used" tag, only after an expired session. */
    lastProvider: SignInProvider?,
    status: SignInStatus,
    onGoogle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxSize()
            .background(MikhuyColors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(40.dp),
    ) {
        About(Modifier.weight(1f))
        // Scrolls on phones that are lower than the mockup.
        Column(Modifier.width(360.dp).verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
            SignInCard(expired, lastProvider.takeIf { expired }, status, onGoogle)
        }
    }
}

@Composable
private fun About(modifier: Modifier) {
    val text = MikhuyTheme.text
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Mikhuy", style = text.loginLogo, color = MikhuyColors.saffron)
        Text("Cook the world, one country at a time.", style = text.tagline, color = MikhuyColors.textPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (color in listOf(MikhuyColors.saffron, MikhuyColors.magenta, MikhuyColors.teal)) {
                Spacer(Modifier.size(28.dp, 6.dp).background(color, RoundedCornerShape(3.dp)))
            }
        }
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Reason(MikhuyIcons.Globe, "Conquer countries by cooking their dishes")
            Reason(MikhuyIcons.Pot, "Step-by-step guides for every recipe")
            Reason(MikhuyIcons.StatusStar, "Your progress saved on every phone")
        }
    }
}

@Composable
private fun Reason(icon: ImageVector, reason: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = MikhuyColors.teal, modifier = Modifier.size(20.dp))
        Text(reason, style = MikhuyTheme.text.loginReason, color = MikhuyColors.textBody)
    }
}

@Composable
private fun SignInCard(expired: Boolean, lastUsed: SignInProvider?, status: SignInStatus, onGoogle: () -> Unit) {
    val text = MikhuyTheme.text
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MikhuyColors.surfaceRaised)
            .border(1.dp, MikhuyColors.borderStrong, shape)
            .padding(start = 22.dp, top = 22.dp, end = 22.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (expired) {
            Text("Welcome back!", style = text.panelTitle, color = MikhuyColors.textPrimary)
            ExpiredNotice()
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Sign in to start cooking", style = text.panelTitle, color = MikhuyColors.textPrimary)
                Text("One account keeps your map, dishes and streak.", style = text.body, color = MikhuyColors.textMuted)
            }
        }
        if (status == SignInStatus.Failed) {
            Text(
                "Sign-in didn't work. Please try again.",
                style = text.loginNotice,
                color = MikhuyColors.magenta,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        ProviderButton(
            label = "Continue with Google",
            logo = MikhuyIcons.GoogleLogo,
            loading = status == SignInStatus.InProgress,
            enabled = status != SignInStatus.InProgress,
            lastUsed = lastUsed == SignInProvider.Google,
            onClick = onGoogle,
        )
        // TODO(Apple): sign in with Apple, with Apple's own logo artwork or native button.
        ProviderButton(
            label = "Sign in with Apple",
            logo = null,
            loading = false,
            enabled = false,
            lastUsed = lastUsed == SignInProvider.Apple,
            onClick = {},
            modifier = Modifier.alpha(0.5f),
        )
        Terms()
    }
}

@Composable
private fun ExpiredNotice() {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MikhuyColors.magenta.copy(alpha = 0.12f))
            .border(1.dp, MikhuyColors.magenta.copy(alpha = 0.45f), shape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(MikhuyIcons.Clock, null, tint = MikhuyColors.magenta, modifier = Modifier.padding(top = 1.dp).size(18.dp))
        Text(
            "Your session has expired. Sign in again to keep cooking: your progress is safe.",
            style = MikhuyTheme.text.loginNotice,
            color = MikhuyColors.textPrimary,
        )
    }
}

/**
 * White pill with the provider's colors, so not the app's fonts: the system font, as Google's button
 * guidelines ask for Roboto on Android.
 */
@Composable
private fun ProviderButton(
    label: String,
    logo: ImageVector?,
    loading: Boolean,
    enabled: Boolean,
    lastUsed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color(0xFFDADCE0), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick, indication = ripple(color = Color.Black), interactionSource = null)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        when {
            loading -> CircularProgressIndicator(Modifier.size(20.dp), color = MikhuyColors.background, strokeWidth = 2.dp)
            logo != null -> Image(logo, null, Modifier.size(20.dp))
        }
        Text(label, style = TextStyle(fontWeight = FontWeight.Medium, fontSize = 15.sp), color = Color(0xFF1F1F1F), maxLines = 1)
        if (lastUsed) {
            Text(
                "Last used",
                style = MikhuyTheme.text.badge.copy(fontSize = 11.sp),
                color = MikhuyColors.onPrimary,
                modifier = Modifier.background(MikhuyColors.teal, RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun Terms() {
    val link = TextLinkStyles(SpanStyle(color = MikhuyColors.saffron, fontWeight = FontWeight.Bold))
    Text(
        buildAnnotatedString {
            append("By continuing you agree to the ")
            withLink(LinkAnnotation.Url(TERMS_URL, link)) { append("Terms of use") }
            append(" and confirm you've read the ")
            withLink(LinkAnnotation.Url(PRIVACY_URL, link)) { append("Privacy policy") }
            append(".")
        },
        style = MikhuyTheme.text.loginTerms.copy(textAlign = TextAlign.Center),
        color = MikhuyColors.textMuted,
        modifier = Modifier.fillMaxWidth(),
    )
}

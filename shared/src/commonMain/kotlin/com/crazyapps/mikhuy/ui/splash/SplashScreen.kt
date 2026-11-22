package com.crazyapps.mikhuy.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.dashedBorder
import com.crazyapps.mikhuy.ui.shell.ProgressBar
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

private const val SPLASH_MILLIS = 1500

/** Splash.dc.html: placeholder image, logo, tagline, loading bar. Calls [onFinished] when the bar is full. */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(SPLASH_MILLIS, easing = FastOutSlowInEasing))
        onFinished()
    }
    val text = MikhuyTheme.text

    Box(
        Modifier
            .fillMaxSize()
            .background(MikhuyColors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 56.dp, vertical = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
            // Placeholder until the splash image exists: 360 × 280, shrinks on smaller screens.
            Box(
                Modifier
                    .weight(1f, fill = false)
                    .widthIn(max = 360.dp)
                    .aspectRatio(360f / 280f)
                    .dashedBorder(MikhuyColors.placeholderBorder, 2.dp, 24.dp, MikhuyColors.surfaceRaised)
                    .semantics { contentDescription = "Splash image placeholder" },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(MikhuyIcons.Photo, null, tint = MikhuyColors.textMuted, modifier = Modifier.size(40.dp))
                    Text("Splash image", style = text.placeholderTitle, color = MikhuyColors.textMuted)
                    Text("placeholder", style = text.label, color = MikhuyColors.textMuted)
                }
            }

            Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Mikhuy", style = text.splashLogo, color = MikhuyColors.saffron)
                Text("Cook the world, one country at a time.", style = text.tagline, color = MikhuyColors.textPrimary)
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (color in listOf(MikhuyColors.saffron, MikhuyColors.magenta, MikhuyColors.teal)) {
                        Spacer(Modifier.size(28.dp, 6.dp).background(color, RoundedCornerShape(3.dp)))
                    }
                }
                ProgressBar(
                    fraction = progress.value,
                    modifier = Modifier.padding(top = 18.dp).width(220.dp).height(8.dp),
                )
                Text("Loading your map…", style = text.label, color = MikhuyColors.textMuted)
            }
        }
    }
}

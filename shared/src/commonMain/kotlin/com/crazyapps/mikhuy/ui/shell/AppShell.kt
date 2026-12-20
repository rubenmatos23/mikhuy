package com.crazyapps.mikhuy.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.game.ConquestStats
import com.crazyapps.mikhuy.ui.common.MikhuyIconButton
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.Pill
import com.crazyapps.mikhuy.ui.common.formatConquest
import com.crazyapps.mikhuy.ui.common.formatThousands
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/** Values shown in the top bar. Both stats are shown until the open decision is made. */
data class TopBarStats(
    val conquest: ConquestStats,
    val chefXp: Int,
    val chefLevel: Int,
)

/** Top bar (46 dp), content, empty bottom bar (50 dp). Same on every screen after the splash. */
@Composable
fun AppShell(
    /** Null while there is no home data: only the logo and the settings button show. */
    stats: TopBarStats?,
    onSettingsClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MikhuyColors.background)) {
        TopBar(stats, onSettingsClick)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            content = content,
        )
        BottomBar()
    }
}

@Composable
private fun TopBar(stats: TopBarStats?, onSettingsClick: () -> Unit) {
    val text = MikhuyTheme.text
    Box(
        Modifier
            .fillMaxWidth()
            .background(MikhuyColors.surface)
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(MikhuyColors.border, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(
            Modifier.fillMaxWidth().height(46.dp).padding(start = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text("Mikhuy", style = text.logo, color = MikhuyColors.saffron)

            if (stats != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Conquered", style = text.label, color = MikhuyColors.textMuted)
                ProgressBar(fraction = stats.conquest.percent / 100f, Modifier.width(120.dp).height(8.dp))
                Text(formatConquest(stats.conquest), style = text.statValue, color = MikhuyColors.textPrimary)
            }

            if (stats != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Chef XP", style = text.label, color = MikhuyColors.textMuted)
                Text(formatThousands(stats.chefXp), style = text.statValue, color = MikhuyColors.textPrimary)
                Pill(MikhuyColors.magenta) {
                    Text(
                        "Lv ${stats.chefLevel}",
                        style = text.badge,
                        color = MikhuyColors.onPrimary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Opens the account screen once it is designed; does nothing for now.
            MikhuyIconButton(MikhuyIcons.Settings, "Settings and account", onSettingsClick)
        }
    }
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, cornerRadius: Dp = 4.dp) {
    Box(modifier.clip(RoundedCornerShape(cornerRadius)).background(MikhuyColors.border)) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(MikhuyColors.saffron),
        )
    }
}

/** Empty in the MVP; reserved for rivalry and challenges. */
@Composable
private fun BottomBar() {
    Box(
        Modifier
            .fillMaxWidth()
            .background(MikhuyColors.surface)
            .drawBehind {
                val y = 0.5.dp.toPx()
                drawLine(MikhuyColors.border, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .semantics { contentDescription = "Main navigation" },
    ) {
        Spacer(Modifier.fillMaxWidth().height(50.dp))
    }
}

package com.crazyapps.mikhuy.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.ui.theme.MikhuyColors

/**
 * Top bar of the full-screen pages (v3: dish detail, settings, passport): 60 dp on the surface
 * colour with a bottom border, a back button, then [content].
 */
@Composable
fun ScreenHeader(
    onBack: () -> Unit,
    backLabel: String,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(60.dp)
            .background(MikhuyColors.surface)
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(MikhuyColors.border, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            .padding(start = 6.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MikhuyIconButton(MikhuyIcons.Back, backLabel, onBack, tint = MikhuyColors.textPrimary)
        content()
    }
}

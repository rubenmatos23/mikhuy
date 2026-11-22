package com.crazyapps.mikhuy.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/** Legend bottom-left on the home map (Main.dc.html). */
@Composable
fun MapLegend(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .clip(shape)
            .background(MikhuyColors.legendBackground)
            .border(1.dp, MikhuyColors.border, shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LegendItem("Locked", fill = MikhuyColors.countryLocked, border = MikhuyColors.borderStrong, borderWidth = 1)
        LegendItem("Not started", fill = Color.Transparent, border = MikhuyColors.countryNotStartedOutline, borderWidth = 1.5f)
        LegendItem("In progress", fill = MikhuyColors.countryInProgress)
        LegendItem("Conquered", fill = MikhuyColors.countryConquered)
    }
}

@Composable
private fun LegendItem(label: String, fill: Color, border: Color? = null, borderWidth: Number = 0) {
    val shape = RoundedCornerShape(4.dp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        var swatch = Modifier.size(12.dp).clip(shape).background(fill)
        if (border != null) swatch = swatch.border(borderWidth.toFloat().dp, border, shape)
        Spacer(swatch)
        Text(label, style = MikhuyTheme.text.labelSmall, color = MikhuyColors.textMuted)
    }
}

/** +/− buttons bottom-right. */
@Composable
fun ZoomButtons(onZoomIn: () -> Unit, onZoomOut: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ZoomButton("+", "Zoom in", onZoomIn)
        ZoomButton("−", "Zoom out", onZoomOut)
    }
}

@Composable
private fun ZoomButton(symbol: String, description: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .size(44.dp)
            .clip(shape)
            .background(MikhuyColors.surfaceRaised)
            .border(1.dp, MikhuyColors.borderStrong, shape)
            .clickable(role = Role.Button, onClick = onClick, indication = ripple(), interactionSource = null)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = MikhuyTheme.text.zoomButton, color = MikhuyColors.textPrimary)
    }
}

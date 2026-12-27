package com.crazyapps.mikhuy.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

private const val DISABLED_ALPHA = 0.45f

/**
 * Saffron main-action pill, raised: a darker 4 dp edge below, like the mockups' box-shadow.
 * Used for "Start cooking", "Let's cook", "Next step" and "Take photo".
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    textStyle: TextStyle = MikhuyTheme.text.primaryButton,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    iconSize: Dp = 18.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp),
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(height / 2)
    Box(modifier.alpha(if (enabled) 1f else DISABLED_ALPHA).padding(bottom = 4.dp)) {
        Row(
            Modifier
                .height(height)
                .drawBehind {
                    val edge = 4.dp.toPx()
                    drawRoundRect(
                        MikhuyColors.saffronPressedEdge,
                        topLeft = Offset(0f, edge),
                        size = size,
                        cornerRadius = CornerRadius(size.height / 2),
                    )
                }
                .clip(shape)
                .background(MikhuyColors.saffron)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick, indication = ripple(), interactionSource = null)
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            leadingIcon?.let { Icon(it, null, tint = MikhuyColors.onPrimary, modifier = Modifier.size(iconSize)) }
            Text(text, style = textStyle, color = MikhuyColors.onPrimary)
            trailingIcon?.let { Icon(it, null, tint = MikhuyColors.onPrimary, modifier = Modifier.size(iconSize)) }
        }
    }
}

/** Outlined pill (2 dp strong border): "Back", "Back to steps". */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(23.dp)
    Row(
        modifier
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .height(46.dp)
            .clip(shape)
            .border(2.dp, MikhuyColors.borderStrong, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick, indication = ripple(), interactionSource = null)
            .padding(start = if (leadingIcon != null) 16.dp else 22.dp, end = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        leadingIcon?.let { Icon(it, null, tint = MikhuyColors.textPrimary, modifier = Modifier.size(18.dp)) }
        Text(text, style = MikhuyTheme.text.cookButtonSecondary, color = MikhuyColors.textPrimary)
    }
}

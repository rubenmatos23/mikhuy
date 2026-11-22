package com.crazyapps.mikhuy.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.ui.theme.MikhuyColors

/** Row of 5 dots: filled saffron = cooked, outline = not yet. */
@Composable
fun ProgressDots(
    cooked: Int,
    modifier: Modifier = Modifier,
    total: Int = ProgressRules.DISHES_PER_COUNTRY,
    dotSize: Dp = 10.dp,
    gap: Dp = 4.dp,
) {
    Row(
        modifier.semantics { contentDescription = "$cooked of $total cooked" },
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        repeat(total) { i ->
            Canvas(Modifier.size(dotSize)) {
                if (i < cooked) {
                    drawCircle(MikhuyColors.saffron)
                } else {
                    val stroke = 1.8.dp.toPx()
                    drawCircle(MikhuyColors.outline, radius = (size.minDimension - stroke) / 2, style = Stroke(stroke))
                }
            }
        }
    }
}

/** Dashed placeholder where the mockups show a photo that does not exist yet. */
@Composable
fun PhotoPlaceholder(
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    fill: Color = MikhuyColors.placeholderFill,
    borderColor: Color = MikhuyColors.placeholderBorder,
    borderWidth: Dp = 1.dp,
    iconSize: Dp = 18.dp,
    iconColor: Color = MikhuyColors.placeholderIcon,
    content: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier
            .size(width, height)
            .dashedBorder(borderColor, borderWidth, cornerRadius, fill)
            .semantics { contentDescription = "Photo placeholder" },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(MikhuyIcons.Photo, contentDescription = null, tint = iconColor, modifier = Modifier.size(iconSize))
            content?.invoke()
        }
    }
}

fun Modifier.dashedBorder(color: Color, width: Dp, cornerRadius: Dp, fill: Color = Color.Transparent): Modifier =
    drawBehind {
        val stroke = width.toPx()
        val radius = CornerRadius(cornerRadius.toPx())
        drawRoundRect(fill, cornerRadius = radius)
        drawRoundRect(
            color = color,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius(radius.x - stroke / 2),
            style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(stroke * 3, stroke * 3))),
        )
    }

/** Round, borderless 44 dp icon button (settings, close, back). */
@Composable
fun MikhuyIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MikhuyColors.iconButton,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick, indication = ripple(), interactionSource = null)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Small rounded pill (level badge, "Cook", score). */
@Composable
fun Pill(
    background: Color,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    content: @Composable () -> Unit,
) {
    Box(modifier.clip(RoundedCornerShape(cornerRadius)).background(background), contentAlignment = Alignment.Center) {
        content()
    }
}

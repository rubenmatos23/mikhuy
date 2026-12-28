package com.crazyapps.mikhuy.ui.cooking

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.LoadingIndicator
import com.crazyapps.mikhuy.ui.common.PrimaryButton
import com.crazyapps.mikhuy.ui.common.SecondaryButton
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/** CookFinish.dc.html: "Your … is ready!", what a good score gives, photo tips, "Take photo" (stub). */
@Composable
internal fun CookFinishPage(
    dish: Dish,
    countryName: String,
    cookedScore: Int?,
    cooked: Int,
    total: Int,
    steps: DishSteps,
    onBackToSteps: () -> Unit,
    onTakePhoto: () -> Unit,
    scoring: Boolean = false,
    canTakePhoto: Boolean = true,
) {
    val text = MikhuyTheme.text
    Column(Modifier.fillMaxSize()) {
        CookBody(Modifier.weight(1f), top = 14) {
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            ) {
                Text(
                    "Your ${dish.name.replaceFirstChar { it.lowercase() }} is ready!",
                    style = text.finishTitle,
                    color = MikhuyColors.saffron,
                )
                Text(steps.serve, style = text.finishBody, color = MikhuyColors.textPrimary)
                ScoreGoal(countryName, cookedScore, cooked, total)
            }
            CookCard(
                Modifier.width(290.dp).align(Alignment.CenterVertically),
                top = 12,
                bottom = 12,
                gap = 8,
            ) {
                CardTitle("Tips for a better score")
                PhotoTip(MikhuyIcons.Sun, "Use daylight, near a window")
                PhotoTip(MikhuyIcons.Target, "Show the whole bowl or plate")
                PhotoTip(MikhuyIcons.Star, "Add the toppings, they count")
                PhotoTip(MikhuyIcons.Landscape, "Keep the background simple")
            }
        }
        CookFooter {
            SecondaryButton("Back to steps", onBackToSteps, leadingIcon = MikhuyIcons.ArrowLeft)
            Spacer(Modifier.weight(1f))
            if (scoring) LoadingIndicator(size = 22.dp)
            // Until the in-app camera and AI scoring exist: a stub, or the score picker in debug builds.
            PrimaryButton(
                text = "Take photo",
                onClick = onTakePhoto,
                height = 46.dp,
                textStyle = text.cookButton,
                leadingIcon = MikhuyIcons.Camera,
                iconSize = 20.dp,
                contentPadding = PaddingValues(horizontal = 26.dp),
                enabled = canTakePhoto,
            )
        }
    }
}

/**
 * Country dots with the next one outlined in magenta: "A score of 50+ makes Mexico 4 of 5".
 * A dish that already counts has no next dot; the line then invites beating the best score
 * (not designed yet).
 */
@Composable
private fun ScoreGoal(countryName: String, best: Int?, cooked: Int, total: Int) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .clip(shape)
            .background(MikhuyColors.surfaceRaised)
            .border(1.dp, MikhuyColors.border, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val next = if (best == null) cooked else -1
        Row(
            Modifier.semantics { contentDescription = "$cooked of $total cooked" },
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            repeat(total) { i ->
                Canvas(Modifier.size(12.dp)) {
                    when {
                        i < cooked -> drawCircle(MikhuyColors.saffron)
                        i == next -> {
                            val stroke = 2.5.dp.toPx()
                            drawCircle(MikhuyColors.magenta, radius = (size.minDimension - stroke) / 2, style = Stroke(stroke))
                        }
                        else -> {
                            val stroke = 2.dp.toPx()
                            drawCircle(MikhuyColors.outline, radius = (size.minDimension - stroke) / 2, style = Stroke(stroke))
                        }
                    }
                }
            }
        }
        Text(
            buildAnnotatedString {
                if (best == null) {
                    append("A score of ${ProgressRules.PASSING_SCORE}+ makes $countryName ")
                    withStyle(SpanStyle(color = MikhuyColors.magenta)) { append("${cooked + 1} of $total") }
                } else {
                    append("Your best score is ")
                    withStyle(SpanStyle(color = MikhuyColors.magenta)) { append("$best") }
                    append(". Beat it!")
                }
            },
            style = MikhuyTheme.text.finishDots,
            color = MikhuyColors.textPrimary,
        )
    }
}

@Composable
private fun PhotoTip(icon: ImageVector, tip: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = MikhuyColors.teal, modifier = Modifier.size(20.dp))
        Text(tip, style = MikhuyTheme.text.ingredient, color = MikhuyColors.textPrimary)
    }
}

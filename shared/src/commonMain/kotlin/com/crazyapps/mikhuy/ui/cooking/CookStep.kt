package com.crazyapps.mikhuy.ui.cooking

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.game.Servings
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.Step
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.PrimaryButton
import com.crazyapps.mikhuy.ui.common.RecipeImage
import com.crazyapps.mikhuy.ui.common.SecondaryButton
import com.crazyapps.mikhuy.ui.common.dashedBorder
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/** CookStep.dc.html: photo placeholder | step text and optional tip | "For this step". Swipe or Back / Next. */
@Composable
internal fun CookStepPage(
    dish: Dish,
    step: Step,
    servings: Int,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val text = MikhuyTheme.text
    val used = step.ingredientIds.mapNotNull { id -> dish.ingredients.firstOrNull { it.id == id } }

    Column(Modifier.fillMaxSize().swipeBetweenPagesUpdated(onNext = onNext, onPrevious = onBack)) {
        CookBody(Modifier.weight(1f)) {
            // The photo was preloaded on the page before; a missing or failed one shows the placeholder.
            RecipeImage(step.image, "Step photo", RoundedCornerShape(16.dp), Modifier.width(200.dp).fillMaxHeight()) {
                StepPhotoPlaceholder(Modifier.fillMaxSize())
            }
            Column(
                // Long steps scroll; the bottom padding keeps the tip box off the footer when scrolled to the end.
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 2.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(step.text, style = text.stepText, color = MikhuyColors.textPrimary)
                step.tip?.let { ChefsTip(it) }
            }
            if (used.isNotEmpty()) {
                CookCard(
                    Modifier.width(210.dp).verticalScroll(rememberScrollState()),
                    top = 10,
                    bottom = 8,
                    gap = 4,
                ) {
                    CardTitle("For this step", Modifier.padding(bottom = 2.dp))
                    used.forEachIndexed { i, ingredient ->
                        val amount = Servings.format(Servings.scale(ingredient.amount, dish.servings, servings))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    if (i < used.lastIndex) {
                                        val y = size.height - 0.5.dp.toPx()
                                        drawLine(MikhuyColors.border, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                                    }
                                }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(amount, style = text.stepAmount, color = MikhuyColors.teal, modifier = Modifier.widthIn(min = 30.dp))
                            Text(ingredient.name, style = text.stepIngredient, color = MikhuyColors.textPrimary)
                        }
                    }
                    Text(
                        if (servings == 1) "Amounts for 1 serving" else "Amounts for $servings servings",
                        style = text.labelSmall,
                        color = MikhuyColors.textMuted,
                    )
                }
            }
        }
        CookFooter {
            SecondaryButton("Back", onBack, leadingIcon = MikhuyIcons.ArrowLeft)
            Text(
                "Swipe or tap to move between steps",
                style = text.label,
                color = MikhuyColors.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            PrimaryButton(
                text = "Next step",
                onClick = onNext,
                height = 46.dp,
                textStyle = text.cookButton,
                trailingIcon = MikhuyIcons.ArrowRight,
                contentPadding = PaddingValues(start = 26.dp, end = 22.dp),
            )
        }
    }
}

/** Shown when the step has no photo, while it loads and when it fails (later a short looping clip). */
@Composable
private fun StepPhotoPlaceholder(modifier: Modifier) {
    Box(
        modifier
            .dashedBorder(MikhuyColors.placeholderBorder, 1.dp, 16.dp, MikhuyColors.surfaceRaised)
            .semantics { contentDescription = "Step photo placeholder; a short looping clip later" },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(MikhuyIcons.Photo, null, tint = MikhuyColors.placeholderIcon, modifier = Modifier.size(30.dp))
            Text("Step photo", style = MikhuyTheme.text.cookStatus, color = MikhuyColors.placeholderIcon)
            Text("looping clip later", style = MikhuyTheme.text.labelSmall, color = MikhuyColors.placeholderIcon)
        }
    }
}

/** Saffron-tinted box: lightbulb, "Chef's tip" in Fredoka, then the tip. */
@Composable
private fun ChefsTip(tip: String) {
    val text = MikhuyTheme.text
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .clip(shape)
            .background(MikhuyColors.saffron.copy(alpha = 0.1f))
            .border(1.dp, MikhuyColors.saffron.copy(alpha = 0.35f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(MikhuyIcons.Lightbulb, null, tint = MikhuyColors.saffron, modifier = Modifier.padding(top = 1.dp).size(18.dp))
        Text(
            buildAnnotatedString {
                withStyle(text.statusEmphasis.toSpanStyle().copy(color = MikhuyColors.saffron)) { append("Chef's tip ") }
                withStyle(SpanStyle(color = MikhuyColors.textPrimary)) { append(tip) }
            },
            style = text.tip,
        )
    }
}

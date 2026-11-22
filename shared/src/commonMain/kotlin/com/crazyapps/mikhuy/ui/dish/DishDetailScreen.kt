package com.crazyapps.mikhuy.ui.dish

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.game.Servings
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.PlayerProgress
import com.crazyapps.mikhuy.ui.common.Flag
import com.crazyapps.mikhuy.ui.common.MikhuyIconButton
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.PhotoPlaceholder
import com.crazyapps.mikhuy.ui.common.ProgressDots
import com.crazyapps.mikhuy.ui.common.formatDuration
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/** DishDetail.dc.html: full screen inside the app shell (map and panel hidden). */
@Composable
fun DishDetailScreen(
    dish: Dish,
    country: Country,
    progress: PlayerProgress,
    onBack: () -> Unit,
    onUploadImage: () -> Unit,
    onStartCooking: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = MikhuyTheme.text
    var servings by rememberSaveable(dish.id) { mutableIntStateOf(dish.servings) }

    Column(modifier.fillMaxSize()) {
        // Header: back, name, meta line, flag
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, top = 6.dp, end = 16.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MikhuyIconButton(MikhuyIcons.Back, "Back to map", onBack, tint = MikhuyColors.textPrimary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(dish.name, style = text.screenTitle, color = MikhuyColors.textPrimary)
                Text(
                    "${country.name} · ${dish.difficulty.label} · ${formatDuration(dish.timeMinutes)} · Serves ${dish.servings}",
                    style = text.label,
                    color = MikhuyColors.textMuted,
                )
            }
            Flag(country.code, country.name)
        }

        // Body: About + History (scrolls) | Ingredients card
        Row(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(end = 4.dp)
                    .semantics { contentDescription = "About the dish" },
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PhotoPlaceholder(
                        width = 128.dp,
                        height = 88.dp,
                        cornerRadius = 14.dp,
                        fill = MikhuyColors.surfaceItem,
                        iconSize = 24.dp,
                    )
                    TextSection("About", dish.about)
                }
                TextSection("History", dish.history)
            }
            IngredientsCard(
                dish = dish,
                servings = servings,
                onServingsChange = { servings = Servings.clamp(it) },
                modifier = Modifier.width(290.dp).fillMaxHeight(),
            )
        }

        // Bottom row: progress, Upload image (stub), Start cooking (stub)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val cooked = ProgressRules.cookedCount(country, progress)
            val score = ProgressRules.cookedScore(dish, progress)
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ProgressDots(cooked, total = country.dishes.size)
                Text(
                    "${country.name} $cooked of ${country.dishes.size} · " +
                        (score?.let { "best score $it" } ?: "this dish not cooked yet"),
                    style = text.label,
                    color = MikhuyColors.textMuted,
                )
            }
            UploadImageButton(onUploadImage)
            StartCookingButton(onStartCooking)
        }
    }
}

@Composable
private fun TextSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MikhuyTheme.text.sectionTitle, color = MikhuyColors.magenta)
        Text(body, style = MikhuyTheme.text.body, color = MikhuyColors.textBody)
    }
}

@Composable
private fun IngredientsCard(dish: Dish, servings: Int, onServingsChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val text = MikhuyTheme.text
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(MikhuyColors.surfaceRaised)
            .border(1.dp, MikhuyColors.border, shape)
            .semantics { contentDescription = "Ingredients" },
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Ingredients", style = text.sectionTitle, color = MikhuyColors.magenta, modifier = Modifier.weight(1f))
            StepperButton("−", "Fewer servings", enabled = servings > Servings.MIN) { onServingsChange(servings - 1) }
            Text(
                if (servings == 1) "1 serving" else "$servings servings",
                style = text.stepperValue,
                color = MikhuyColors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 64.dp),
            )
            StepperButton("+", "More servings", enabled = servings < Servings.MAX) { onServingsChange(servings + 1) }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
        ) {
            for (ingredient in dish.ingredients) {
                val amount = Servings.format(Servings.scale(ingredient.amount, dish.servings, servings))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            val y = size.height - 0.5.dp.toPx()
                            drawLine(MikhuyColors.border, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        }
                        .padding(vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(amount, style = text.ingredientAmount, color = MikhuyColors.teal, modifier = Modifier.width(56.dp))
                    Text(ingredient.name, style = text.ingredient, color = MikhuyColors.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun StepperButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick, indication = ripple(), interactionSource = null)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            style = MikhuyTheme.text.stepperButton,
            color = if (enabled) MikhuyColors.iconButton else MikhuyColors.iconButton.copy(alpha = 0.35f),
        )
    }
}

/** Open decision: in-app camera only, or gallery allowed? Until decided, this button does nothing. */
@Composable
private fun UploadImageButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .height(44.dp)
            .clip(shape)
            .border(2.dp, MikhuyColors.teal, shape)
            .clickable(role = Role.Button, onClick = onClick, indication = ripple(), interactionSource = null)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(MikhuyIcons.Camera, null, tint = MikhuyColors.teal, modifier = Modifier.size(18.dp))
        Text("Upload image", style = MikhuyTheme.text.button, color = MikhuyColors.teal)
    }
}

/** Saffron, raised (4 dp darker edge below, like the mockup's box-shadow). Cook mode is not built yet. */
@Composable
private fun StartCookingButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.padding(bottom = 4.dp)) {
        Row(
            Modifier
                .height(44.dp)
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
                .clickable(role = Role.Button, onClick = onClick, indication = ripple(), interactionSource = null)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(MikhuyIcons.Play, null, tint = MikhuyColors.onPrimary, modifier = Modifier.size(18.dp))
            Text("Start cooking", style = MikhuyTheme.text.primaryButton, color = MikhuyColors.onPrimary)
        }
    }
}

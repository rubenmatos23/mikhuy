package com.crazyapps.mikhuy.ui.dish

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.game.Servings
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishDetail
import com.crazyapps.mikhuy.ui.common.Flag
import com.crazyapps.mikhuy.ui.common.LoadingIndicator
import com.crazyapps.mikhuy.ui.common.MikhuyIconButton
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.PhotoPlaceholder
import com.crazyapps.mikhuy.ui.common.PrimaryButton
import com.crazyapps.mikhuy.ui.common.RecipeImage
import com.crazyapps.mikhuy.ui.common.ScreenHeader
import com.crazyapps.mikhuy.ui.common.dishMeta
import com.crazyapps.mikhuy.ui.passport.LoadState
import com.crazyapps.mikhuy.ui.settings.LoadFailed
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/**
 * DishDetail.dc.html and DishDetailCooked.dc.html (v3.1): full screen, no stats top bar and no bottom bar;
 * the dish header is the top bar. The dish comes from `GET /dishes/{dishId}` ([detail]); while it loads
 * only the header shows, and a failure shows Try again.
 */
@Composable
fun DishDetailScreen(
    detail: LoadState<DishDetail>,
    countryCode: CountryCode,
    countryName: String,
    servings: Int,
    onServingsChange: (Int) -> Unit,
    onBack: () -> Unit,
    backLabel: String = "Back to map",
    onRetry: () -> Unit,
    onUploadImage: () -> Unit,
    onStartCooking: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = MikhuyTheme.text
    val loaded = (detail as? LoadState.Ready)?.value
    val dish = loaded?.dish

    Column(modifier.fillMaxSize()) {
        // Header (60 dp top bar): back, name, meta line, flag
        ScreenHeader(onBack = onBack, backLabel = backLabel, modifier = Modifier.padding(bottom = 12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                if (dish != null) {
                    Text(dish.name, style = text.screenTitle, color = MikhuyColors.textPrimary)
                    Text(
                        "$countryName · ${dishMeta(dish.difficulty, dish.timeMinutes)} · Serves ${dish.servings}",
                        style = text.label,
                        color = MikhuyColors.textMuted,
                    )
                }
            }
            Flag(countryCode, countryName)
        }

        if (loaded == null || dish == null) {
            if (detail == LoadState.Failed) LoadFailed(onRetry, Modifier.weight(1f)) else LoadingIndicator(Modifier.weight(1f).fillMaxWidth())
            return@Column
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
                    RecipeImage(dish.image, dish.name, RoundedCornerShape(14.dp)) {
                        PhotoPlaceholder(
                            width = 128.dp,
                            height = 88.dp,
                            cornerRadius = 14.dp,
                            fill = MikhuyColors.surfaceItem,
                            iconSize = 24.dp,
                        )
                    }
                    TextSection("About", dish.about)
                }
                TextSection("History", dish.history)
            }
            IngredientsCard(
                dish = dish,
                servings = servings,
                onServingsChange = onServingsChange,
                modifier = Modifier.width(290.dp).fillMaxHeight(),
            )
        }

        // Bottom row: progress, Upload image (stub), Start cooking
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.weight(1f)) {
                DishStatusPill(loaded.bestScore)
            }
            UploadImageButton(onUploadImage)
            PrimaryButton("Start cooking", onStartCooking, leadingIcon = MikhuyIcons.Play)
        }
    }
}

/**
 * v3.1 dish status, bottom-left: saffron "not cooked yet", or teal "Already prepared · highest score N"
 * once the dish has any attempt, including one below the passing score.
 */
@Composable
private fun DishStatusPill(bestScore: Int?) {
    val color = if (bestScore == null) MikhuyColors.saffron else MikhuyColors.teal
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.12f))
            .border(1.5.dp, color, shape)
            .padding(start = 10.dp, top = 7.dp, end = 14.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            if (bestScore == null) MikhuyIcons.StatusStar else MikhuyIcons.StatusCheck,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
        if (bestScore == null) {
            Text("You haven't cooked this dish yet", style = MikhuyTheme.text.dishStatus, color = color)
        } else {
            Text(
                buildAnnotatedString {
                    append("Already prepared · highest score ")
                    withStyle(MikhuyTheme.text.dishStatusScore.toSpanStyle()) { append(bestScore.toString()) }
                },
                style = MikhuyTheme.text.dishStatus,
                color = color,
            )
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

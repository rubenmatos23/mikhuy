package com.crazyapps.mikhuy.ui.passport

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.model.CookedDish
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.DishId
import com.crazyapps.mikhuy.model.DishStatus
import com.crazyapps.mikhuy.model.PassportCountry
import com.crazyapps.mikhuy.ui.common.Flag
import com.crazyapps.mikhuy.ui.common.LoadingIndicator
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.ProgressDots
import com.crazyapps.mikhuy.ui.common.ScreenHeader
import com.crazyapps.mikhuy.ui.common.dashedBorder
import com.crazyapps.mikhuy.ui.common.formatDayMonth
import com.crazyapps.mikhuy.ui.settings.LoadFailed
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/**
 * PassportCountry.dc.html (v3): the 5 dishes of a country, cooked first. Photos are placeholders until
 * the camera exists; tapping a photo (full-screen view) is not designed yet, so it does nothing.
 * A dish not cooked opens its dish detail.
 */
@Composable
fun PassportCountryScreen(
    code: CountryCode,
    /** Shown before the payload arrives and in the Back label, e.g. "Europe". */
    continentName: String,
    state: LoadState<PassportCountry>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onCookDish: (DishId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = MikhuyTheme.text
    val country = (state as? LoadState.Ready)?.value
    Column(modifier.fillMaxSize().background(MikhuyColors.background)) {
        ScreenHeader(onBack = onBack, backLabel = "Back to $continentName") {
            Spacer(Modifier.size(4.dp))
            Flag(code, country?.name ?: code, Modifier.size(42.dp, 28.dp))
            Spacer(Modifier.size(4.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(country?.name ?: "", style = text.screenTitle, color = MikhuyColors.textPrimary)
                country?.let {
                    val left = it.dishesTotal - it.dishesCooked
                    val progress = if (left == 0) "conquered" else "$left to conquer"
                    Text(
                        "$continentName · ${it.dishesCooked} of ${it.dishesTotal} cooked · $progress",
                        style = text.label,
                        color = MikhuyColors.textMuted,
                    )
                }
            }
            country?.let { ProgressDots(it.dishesCooked, total = it.dishesTotal, dotSize = 12.dp, gap = 5.dp) }
        }
        when (state) {
            LoadState.Loading -> LoadingIndicator(Modifier.weight(1f).fillMaxWidth())
            LoadState.Failed -> LoadFailed(onRetry, Modifier.weight(1f))
            is LoadState.Ready -> Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (dish in state.value.dishes) DishCard(dish, onCookDish, Modifier.weight(1f))
                }
                Text(
                    "Tap a photo to see it full screen · tap a dish you haven't cooked to open its recipe",
                    style = text.label,
                    color = MikhuyColors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun DishCard(dish: CookedDish, onCook: (DishId) -> Unit, modifier: Modifier) {
    val text = MikhuyTheme.text
    val shape = RoundedCornerShape(14.dp)
    val notCooked = dish.status == DishStatus.NotCooked
    val score = dish.bestScore
    val description = when (dish.status) {
        DishStatus.Cooked -> "${dish.name}, your photo, score $score"
        DishStatus.Tried -> "${dish.name}, tried, score $score, does not count yet"
        DishStatus.NotCooked -> "${dish.name}, not cooked yet"
    }
    Column(
        modifier
            .clip(shape)
            .then(
                if (notCooked) Modifier.dashedBorder(MikhuyColors.borderStrong, 1.dp, 14.dp, fill = MikhuyColors.surfaceRaised)
                else Modifier.background(MikhuyColors.surfaceRaised).border(1.dp, MikhuyColors.border, shape)
            )
            .clickable(
                role = Role.Button,
                // Full-screen photo view is not designed yet: tapping a photo does nothing.
                onClick = { if (notCooked) onCook(dish.dishId) },
                indication = ripple(),
                interactionSource = null,
            )
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
            },
    ) {
        // Photo (placeholder until the camera exists); dimmed for a try below 50.
        Box(
            Modifier
                .fillMaxWidth()
                .height(128.dp)
                .background(if (notCooked) MikhuyColors.surface else MikhuyColors.placeholderFill)
                .alpha(if (dish.status == DishStatus.Tried) 0.45f else 1f),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (notCooked) {
                    Icon(MikhuyIcons.Pot, null, tint = MikhuyColors.placeholderBorder, modifier = Modifier.size(28.dp))
                } else {
                    Icon(MikhuyIcons.Photo, null, tint = MikhuyColors.textMuted, modifier = Modifier.size(28.dp))
                    Text("Your photo", style = text.chip, color = MikhuyColors.textMuted)
                }
            }
        }
        Column(
            Modifier.padding(start = 10.dp, top = 8.dp, end = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(dish.name, style = text.cardDishName, color = MikhuyColors.textPrimary, maxLines = 2, modifier = Modifier.heightIn(min = 33.dp))
            when (dish.status) {
                DishStatus.Cooked -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(MikhuyIcons.Check, null, tint = MikhuyColors.teal, modifier = Modifier.size(12.dp))
                    Text("Score $score", style = text.cardStatus, color = MikhuyColors.teal)
                }
                DishStatus.Tried -> Text(
                    "Tried · $score, below ${ProgressRules.PASSING_SCORE}",
                    style = text.cardStatus,
                    color = MikhuyColors.magenta,
                )
                DishStatus.NotCooked -> Text("Not cooked yet", style = text.cardStatus, color = MikhuyColors.textMuted)
            }
            val date = dish.cookedAt?.let(::formatDayMonth)
            Text(
                when {
                    notCooked -> "Tap to cook it"
                    dish.status == DishStatus.Tried -> "Last try ${date.orEmpty()}"
                    else -> "Cooked ${date.orEmpty()}"
                },
                style = text.labelSmall,
                color = MikhuyColors.textMuted,
            )
        }
    }
}

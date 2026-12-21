package com.crazyapps.mikhuy.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.CountryDishes
import com.crazyapps.mikhuy.model.DishId
import com.crazyapps.mikhuy.model.DishStatus
import com.crazyapps.mikhuy.model.DishSummary
import com.crazyapps.mikhuy.ui.common.MikhuyIconButton
import com.crazyapps.mikhuy.ui.common.LoadingIndicator
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.PhotoPlaceholder
import com.crazyapps.mikhuy.ui.common.Pill
import com.crazyapps.mikhuy.ui.common.ProgressDots
import com.crazyapps.mikhuy.ui.common.RecipeImage
import com.crazyapps.mikhuy.ui.common.dishMeta
import com.crazyapps.mikhuy.ui.passport.LoadState
import com.crazyapps.mikhuy.ui.settings.LoadFailed
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

val CountryPanelWidth = 330.dp

/**
 * The panel that slides in from the right (CountrySelected / CountryConquered .dc.html). The dishes
 * come from `GET /countries/{code}/dishes` ([dishes]); until it answers, the header shows [name],
 * [cooked] and [total] from the map.
 */
@Composable
fun CountryPanel(
    code: CountryCode,
    name: String,
    cooked: Int,
    total: Int,
    dishes: LoadState<CountryDishes>,
    onDishClick: (DishId) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = MikhuyTheme.text
    val payload = (dishes as? LoadState.Ready)?.value?.takeIf { it.code == code }
    val countryName = payload?.name ?: name
    val cooked = payload?.dishesCooked ?: cooked
    val total = payload?.dishesTotal ?: total
    val conquered = cooked == total

    Column(
        modifier
            .width(CountryPanelWidth)
            .fillMaxHeight()
            .background(MikhuyColors.surface)
            .drawBehind { drawLine(MikhuyColors.border, Offset(0.5.dp.toPx(), 0f), Offset(0.5.dp.toPx(), size.height), 1.dp.toPx()) }
            .semantics { contentDescription = "Dishes of $countryName" },
    ) {
        Row(
            Modifier.padding(start = 16.dp, top = 10.dp, end = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(countryName, style = text.panelTitle, color = MikhuyColors.textPrimary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgressDots(cooked, total = total)
                    if (conquered) {
                        Text("Conquered", style = text.statusEmphasis, color = MikhuyColors.saffron)
                        Text("· all $total cooked", style = text.label, color = MikhuyColors.textMuted)
                    } else {
                        Text(
                            "$cooked of $total cooked · ${total - cooked} to conquer",
                            style = text.label,
                            color = MikhuyColors.textMuted,
                        )
                    }
                }
            }
            MikhuyIconButton(MikhuyIcons.Close, "Close country", onClose, iconSize = 20.dp)
        }

        when {
            payload != null -> Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (dish in payload.dishes) {
                    DishRow(dish, onClick = { onDishClick(dish.id) })
                }
            }
            dishes == LoadState.Failed -> LoadFailed(onRetry, Modifier.weight(1f))
            else -> LoadingIndicator(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun DishRow(dish: DishSummary, onClick: () -> Unit) {
    // A score shows once the dish counts; a tried dish still says "Cook".
    val score = dish.bestScore.takeIf { dish.status == DishStatus.Cooked }
    val text = MikhuyTheme.text
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(MikhuyColors.surfaceItem)
            .border(1.dp, MikhuyColors.border, shape)
            .clickable(role = Role.Button, onClick = onClick, indication = ripple(), interactionSource = null)
            .padding(start = 6.dp, top = 4.dp, end = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RecipeImage(dish.image, dish.name, RoundedCornerShape(10.dp)) {
            PhotoPlaceholder(width = 58.dp, height = 42.dp, cornerRadius = 10.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(dish.name, style = text.dishName, color = MikhuyColors.textPrimary)
            Text(dishMeta(dish.difficulty, dish.timeMinutes), style = text.labelSmall, color = MikhuyColors.textMuted)
        }
        if (score != null) {
            Pill(MikhuyColors.tealSoft) {
                Row(
                    Modifier.padding(horizontal = 9.dp, vertical = 3.dp).semantics { contentDescription = "Cooked, score $score" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(MikhuyIcons.Check, null, tint = MikhuyColors.teal, modifier = Modifier.size(11.dp))
                    Text("$score", style = text.badge, color = MikhuyColors.teal)
                }
            }
        } else {
            Pill(MikhuyColors.saffron) {
                Text("Cook", style = text.badge, color = MikhuyColors.onPrimary, modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp))
            }
        }
    }
}

package com.crazyapps.mikhuy.ui.cooking

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.game.Servings
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.PrimaryButton
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/** CookPrep.dc.html: ingredients (scaled) and tools to tick, then "Let's cook". */
@Composable
internal fun CookPrepPage(
    dish: Dish,
    steps: DishSteps,
    servings: Int,
    isTicked: (String) -> Boolean,
    onToggle: (String) -> Unit,
    pulse: Boolean,
    onLetsCook: () -> Unit,
) {
    val text = MikhuyTheme.text
    Column(Modifier.fillMaxSize()) {
        CookBody(Modifier.weight(1f), gap = 14) {
            CookCard(Modifier.weight(1f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CardTitle("Ingredients")
                    Text(
                        if (servings == 1) "for 1 serving" else "for $servings servings",
                        style = text.label,
                        color = MikhuyColors.textMuted,
                        modifier = Modifier.padding(bottom = 1.dp),
                    )
                }
                // Two columns, filled row by row like the mockup's grid.
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (pair in dish.ingredients.chunked(2)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            for (ingredient in pair) {
                                val key = "ingredient:${ingredient.id}"
                                val amount = Servings.format(Servings.scale(ingredient.amount, dish.servings, servings))
                                CheckRow(
                                    checked = isTicked(key),
                                    onToggle = { onToggle(key) },
                                    amount = amount,
                                    name = ingredient.name,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            CookCard(Modifier.width(230.dp).fillMaxHeight()) {
                CardTitle("Tools")
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    steps.tools.forEachIndexed { i, tool ->
                        val key = "tool:$i"
                        CheckRow(checked = isTicked(key), onToggle = { onToggle(key) }, amount = null, name = tool)
                    }
                }
            }
        }
        CookFooter {
            InstructionBox()
            Spacer(Modifier.weight(1f))
            LetsCookButton(pulse, onLetsCook)
        }
    }
}

/** A checklist row: 20 dp box, optional teal amount, name; ticked rows turn muted. */
@Composable
private fun CheckRow(checked: Boolean, onToggle: () -> Unit, amount: String?, name: String, modifier: Modifier = Modifier) {
    val text = MikhuyTheme.text
    Row(
        modifier
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(8.dp))
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() }, indication = ripple(), interactionSource = null),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CheckBox(checked)
        if (amount != null) {
            Text(amount, style = text.checkAmount, color = MikhuyColors.teal, modifier = Modifier.widthIn(min = 44.dp))
        }
        Text(name, style = text.ingredient, color = if (checked) MikhuyColors.textMuted else MikhuyColors.textPrimary)
    }
}

@Composable
private fun CheckBox(checked: Boolean) {
    val shape = RoundedCornerShape(5.dp)
    Box(
        Modifier
            .size(20.dp)
            .clip(shape)
            .then(
                if (checked) Modifier.background(MikhuyColors.saffron)
                else Modifier.border(2.dp, MikhuyColors.outline, shape),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(MikhuyIcons.Check, null, tint = MikhuyColors.onPrimary, modifier = Modifier.size(14.dp))
    }
}

/** "Tick what you have ready before you start": teal border, checkbox icon. */
@Composable
private fun InstructionBox() {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .clip(shape)
            .background(MikhuyColors.teal.copy(alpha = 0.12f))
            .border(1.5.dp, MikhuyColors.teal, shape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(MikhuyIcons.CheckSquare, null, tint = MikhuyColors.teal, modifier = Modifier.size(20.dp))
        Text("Tick what you have ready before you start", style = MikhuyTheme.text.instruction, color = MikhuyColors.textPrimary)
    }
}

/**
 * Pulses 1.0× → 1.2× → 1.0× (1.2 s per cycle, ease-in-out, from its centre) until tapped.
 * Scaling is drawn outside the layout bounds (graphicsLayer, no clipping). At 1.2× the button
 * grows about 15 dp each side, so it sits 12 dp further in than the mockup's 16 dp margin and
 * never reaches the screen edge; the 64 dp footer has room for the extra height.
 */
@Composable
private fun LetsCookButton(pulse: Boolean, onClick: () -> Unit) {
    val scale = if (pulse) {
        val transition = rememberInfiniteTransition(label = "lets cook pulse")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.2f,
            animationSpec = infiniteRepeatable(tween(600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "scale",
        ).value
    } else {
        1f
    }
    PrimaryButton(
        text = "Let's cook",
        onClick = onClick,
        modifier = Modifier.padding(end = 12.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        height = 46.dp,
        textStyle = MikhuyTheme.text.cookButton,
        trailingIcon = MikhuyIcons.ArrowRight,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 26.dp),
    )
}
